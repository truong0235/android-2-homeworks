package com.iot.example;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.DhcpInfo;
import android.net.wifi.WifiManager;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

public class LgTvController {

    private static final int TV_NETWORK_TIMEOUT_MS = 3000;
    private static final int LG_DISCOVERY_TIMEOUT_MS = 3500;
    private static final int LG_WEBSOCKET_PORT = 3000;
    private static final int WOL_PORT = 9;
    private static final String LG_DISCOVERY_ST = "urn:lge-com:service:webos-second-screen:1";
    private static final String PREFS_NAME = "lg_tv_prefs";
    private static final String PREF_WEBOS_CLIENT_KEY = "webos_client_key";

    private final Context appContext;
    private final WifiManager wifiManager;
    private final ExecutorService networkExecutor;
    private final OkHttpClient okHttpClient;
    private String webOsClientKey;

    public interface DiscoveryCallback {
        void onFound(DiscoveryResult result);

        void onNotFound();

        void onError(String message);
    }

    public interface CommandCallback {
        void onSuccess();

        void onError(String message);
    }

    public static class DiscoveryResult {
        private final String name;
        private final String ipAddress;

        public DiscoveryResult(String name, String ipAddress) {
            this.name = name;
            this.ipAddress = ipAddress;
        }

        public String getName() {
            return name;
        }

        public String getIpAddress() {
            return ipAddress;
        }
    }

    public LgTvController(Context appContext, WifiManager wifiManager, ExecutorService networkExecutor) {
        this.appContext = appContext;
        this.wifiManager = wifiManager;
        this.networkExecutor = networkExecutor;
        this.okHttpClient = new OkHttpClient.Builder()
                .connectTimeout(TV_NETWORK_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .readTimeout(TV_NETWORK_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .build();

        SharedPreferences sharedPreferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        webOsClientKey = sharedPreferences.getString(PREF_WEBOS_CLIENT_KEY, null);
    }

    public void scanForTv(String fallbackName, DiscoveryCallback callback) {
        networkExecutor.submit(() -> {
            WifiManager.MulticastLock multicastLock = null;
            DatagramSocket socket = null;
            try {
                if (wifiManager != null) {
                    multicastLock = wifiManager.createMulticastLock("lg_webos_discovery");
                    multicastLock.setReferenceCounted(false);
                    multicastLock.acquire();
                }

                socket = new DatagramSocket();
                socket.setBroadcast(true);
                socket.setSoTimeout(LG_DISCOVERY_TIMEOUT_MS);

                String requestBody = "M-SEARCH * HTTP/1.1\r\n"
                        + "HOST: 239.255.255.250:1900\r\n"
                        + "MAN: \"ssdp:discover\"\r\n"
                        + "MX: 2\r\n"
                        + "ST: " + LG_DISCOVERY_ST + "\r\n\r\n";

                byte[] requestBytes = requestBody.getBytes(StandardCharsets.UTF_8);
                DatagramPacket requestPacket = new DatagramPacket(
                        requestBytes,
                        requestBytes.length,
                        InetAddress.getByName("239.255.255.250"),
                        1900
                );
                socket.send(requestPacket);

                long deadline = System.currentTimeMillis() + LG_DISCOVERY_TIMEOUT_MS;
                while (System.currentTimeMillis() < deadline) {
                    byte[] responseBytes = new byte[2048];
                    DatagramPacket responsePacket = new DatagramPacket(responseBytes, responseBytes.length);
                    try {
                        socket.receive(responsePacket);
                    } catch (SocketTimeoutException timeoutException) {
                        break;
                    }

                    String responseText = new String(
                            responsePacket.getData(),
                            0,
                            responsePacket.getLength(),
                            StandardCharsets.UTF_8
                    );
                    String serviceType = parseSsdpHeader(responseText, "st");
                    String location = parseSsdpHeader(responseText, "location");
                    if (serviceType == null || location == null || !serviceType.toLowerCase(Locale.US).contains("webos")) {
                        continue;
                    }

                    String ipAddress = new URL(location).getHost();
                    String friendlyName = fetchFriendlyName(location);
                    if (friendlyName == null || friendlyName.isEmpty()) {
                        friendlyName = fallbackName;
                    }
                    callback.onFound(new DiscoveryResult(friendlyName, ipAddress));
                    return;
                }

                callback.onNotFound();
            } catch (Exception exception) {
                callback.onError(exception.getMessage());
            } finally {
                if (socket != null) {
                    socket.close();
                }
                if (multicastLock != null && multicastLock.isHeld()) {
                    multicastLock.release();
                }
            }
        });
    }

    public void powerOn(String macAddress, CommandCallback callback) {
        networkExecutor.submit(() -> {
            try {
                sendWakeOnLanPacket(macAddress);
                callback.onSuccess();
            } catch (IOException exception) {
                callback.onError(exception.getMessage());
            }
        });
    }

    public void powerOff(String ipAddress, CommandCallback callback) {
        networkExecutor.submit(() -> {
            String errorMessage = sendWebOsCommand(ipAddress, "power_off", "ssap://system/turnOff", null);
            if (errorMessage == null) {
                callback.onSuccess();
            } else {
                callback.onError(errorMessage);
            }
        });
    }

    public void volumeUp(String ipAddress, CommandCallback callback) {
        networkExecutor.submit(() -> {
            String errorMessage = sendWebOsCommand(ipAddress, "volume_up", "ssap://audio/volumeUp", null);
            if (errorMessage == null) {
                callback.onSuccess();
            } else {
                callback.onError(errorMessage);
            }
        });
    }

    public void volumeDown(String ipAddress, CommandCallback callback) {
        networkExecutor.submit(() -> {
            String errorMessage = sendWebOsCommand(ipAddress, "volume_down", "ssap://audio/volumeDown", null);
            if (errorMessage == null) {
                callback.onSuccess();
            } else {
                callback.onError(errorMessage);
            }
        });
    }

    public void sendNavigationButton(String ipAddress, String buttonName, CommandCallback callback) {
        networkExecutor.submit(() -> {
            String pointerSocketPath = requestPointerSocket(ipAddress);
            if (pointerSocketPath == null || pointerSocketPath.isEmpty()) {
                callback.onError("Pointer socket unavailable");
                return;
            }

            String errorMessage = sendPointerButton(pointerSocketPath, buttonName);
            if (errorMessage == null) {
                callback.onSuccess();
            } else {
                callback.onError(errorMessage);
            }
        });
    }

    private String parseSsdpHeader(String response, String headerName) {
        String[] lines = response.split("\\r?\\n");
        String normalizedHeader = headerName.toLowerCase(Locale.US) + ":";
        for (String line : lines) {
            String trimmedLine = line.trim();
            if (trimmedLine.toLowerCase(Locale.US).startsWith(normalizedHeader)) {
                return trimmedLine.substring(normalizedHeader.length()).trim();
            }
        }
        return null;
    }

    private String fetchFriendlyName(String locationUrl) throws IOException {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(locationUrl).openConnection();
            connection.setConnectTimeout(TV_NETWORK_TIMEOUT_MS);
            connection.setReadTimeout(TV_NETWORK_TIMEOUT_MS);
            connection.setRequestMethod("GET");
            connection.connect();
            try (InputStream inputStream = connection.getInputStream()) {
                String xml = readStreamToString(inputStream);
                String friendlyName = extractXmlTag(xml, "friendlyName");
                if (friendlyName != null && !friendlyName.isEmpty()) {
                    return friendlyName;
                }
                return extractXmlTag(xml, "modelName");
            }
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private String readStreamToString(InputStream inputStream) throws IOException {
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
        }
        return builder.toString();
    }

    private String extractXmlTag(String xml, String tagName) {
        Pattern pattern = Pattern.compile("<" + tagName + ">([^<]+)</" + tagName + ">", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(xml);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private void sendWakeOnLanPacket(String macAddress) throws IOException {
        byte[] macBytes = parseMacAddress(macAddress);
        byte[] magicPacket = new byte[6 + (16 * macBytes.length)];
        Arrays.fill(magicPacket, 0, 6, (byte) 0xFF);
        for (int packetIndex = 6; packetIndex < magicPacket.length; packetIndex += macBytes.length) {
            System.arraycopy(macBytes, 0, magicPacket, packetIndex, macBytes.length);
        }

        InetAddress broadcastAddress = getBroadcastAddress();
        DatagramPacket packet = new DatagramPacket(magicPacket, magicPacket.length, broadcastAddress, WOL_PORT);
        try (DatagramSocket datagramSocket = new DatagramSocket()) {
            datagramSocket.setBroadcast(true);
            datagramSocket.send(packet);
        }
    }

    private byte[] parseMacAddress(String macAddress) throws IOException {
        String[] parts = macAddress.replace('-', ':').split(":");
        if (parts.length != 6) {
            throw new IOException("Invalid MAC format");
        }

        byte[] macBytes = new byte[6];
        for (int index = 0; index < parts.length; index++) {
            macBytes[index] = (byte) Integer.parseInt(parts[index], 16);
        }
        return macBytes;
    }

    private InetAddress getBroadcastAddress() throws IOException {
        if (wifiManager == null) {
            return InetAddress.getByName("255.255.255.255");
        }

        DhcpInfo dhcpInfo = wifiManager.getDhcpInfo();
        if (dhcpInfo == null) {
            return InetAddress.getByName("255.255.255.255");
        }

        int broadcast = (dhcpInfo.ipAddress & dhcpInfo.netmask) | ~dhcpInfo.netmask;
        byte[] broadcastBytes = new byte[4];
        for (int index = 0; index < 4; index++) {
            broadcastBytes[index] = (byte) ((broadcast >> (index * 8)) & 0xFF);
        }
        return InetAddress.getByAddress(broadcastBytes);
    }

    private String requestPointerSocket(String ipAddress) {
        AtomicReference<String> socketPath = new AtomicReference<>(null);
        String errorMessage = sendWebOsCommand(
                ipAddress,
                "pointer_socket",
                "ssap://com.webos.service.networkinput/getPointerInputSocket",
                null,
                payload -> socketPath.set(payload.optString("socketPath", null))
        );
        if (errorMessage != null) {
            return null;
        }
        return socketPath.get();
    }

    private String sendPointerButton(String pointerSocketPath, String buttonName) {
        CountDownLatch resultLatch = new CountDownLatch(1);
        AtomicReference<String> errorMessage = new AtomicReference<>("Timed out");

        Request request = new Request.Builder()
                .url(pointerSocketPath)
                .build();

        WebSocket webSocket = okHttpClient.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onOpen(@NonNull WebSocket webSocket, @NonNull Response response) {
                String command = "type:button\nname:" + buttonName + "\n\n";
                if (webSocket.send(command)) {
                    errorMessage.set(null);
                    resultLatch.countDown();
                    webSocket.close(1000, "done");
                } else {
                    errorMessage.set("Failed to send pointer command");
                    resultLatch.countDown();
                    webSocket.close(1000, "send_failed");
                }
            }

            @Override
            public void onFailure(@NonNull WebSocket webSocket, @NonNull Throwable throwable, Response response) {
                errorMessage.set(throwable.getMessage());
                resultLatch.countDown();
            }
        });

        try {
            if (!resultLatch.await(TV_NETWORK_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                webSocket.cancel();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            errorMessage.set(exception.getMessage());
        }

        return errorMessage.get();
    }

    private String sendWebOsCommand(String ipAddress, String requestId, String uri, JSONObject requestPayload) {
        return sendWebOsCommand(ipAddress, requestId, uri, requestPayload, null);
    }

    private String sendWebOsCommand(
            String ipAddress,
            String requestId,
            String uri,
            JSONObject requestPayload,
            WebOsPayloadCallback payloadCallback
    ) {
        CountDownLatch resultLatch = new CountDownLatch(1);
        AtomicReference<String> errorMessage = new AtomicReference<>("Timed out");
        AtomicBoolean commandSent = new AtomicBoolean(false);

        Request request = new Request.Builder()
                .url("ws://" + ipAddress + ":" + LG_WEBSOCKET_PORT)
                .build();

        WebSocket webSocket = okHttpClient.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onOpen(@NonNull WebSocket webSocket, @NonNull Response response) {
                webSocket.send(buildRegisterMessage().toString());
            }

            @Override
            public void onMessage(@NonNull WebSocket webSocket, @NonNull String text) {
                try {
                    JSONObject responseJson = new JSONObject(text);
                    String type = responseJson.optString("type");
                    String id = responseJson.optString("id");

                    if ("registered".equals(type)) {
                        JSONObject payload = responseJson.optJSONObject("payload");
                        if (payload != null) {
                            String clientKey = payload.optString("client-key", null);
                            if (clientKey != null && !clientKey.isEmpty()) {
                                webOsClientKey = clientKey;
                                appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                                        .edit()
                                        .putString(PREF_WEBOS_CLIENT_KEY, clientKey)
                                        .apply();
                            }
                        }

                        if (commandSent.compareAndSet(false, true)) {
                            webSocket.send(buildRequestMessage(requestId, uri, requestPayload).toString());
                        }
                        return;
                    }

                    if ("response".equals(type) && requestId.equals(id)) {
                        if (payloadCallback != null) {
                            JSONObject payload = responseJson.optJSONObject("payload");
                            if (payload != null) {
                                payloadCallback.onPayload(payload);
                            }
                        }
                        errorMessage.set(null);
                        resultLatch.countDown();
                        webSocket.close(1000, "done");
                        return;
                    }

                    if ("error".equals(type)) {
                        errorMessage.set(responseJson.optString("error", "LG TV error"));
                        resultLatch.countDown();
                        webSocket.close(1000, "error");
                    }
                } catch (JSONException exception) {
                    errorMessage.set(exception.getMessage());
                    resultLatch.countDown();
                    webSocket.close(1000, "json_error");
                }
            }

            @Override
            public void onFailure(@NonNull WebSocket webSocket, @NonNull Throwable throwable, Response response) {
                errorMessage.set(throwable.getMessage());
                resultLatch.countDown();
            }
        });

        try {
            if (!resultLatch.await(TV_NETWORK_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                webSocket.cancel();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            errorMessage.set(exception.getMessage());
        }

        return errorMessage.get();
    }

    private interface WebOsPayloadCallback {
        void onPayload(JSONObject payload);
    }

    private JSONObject buildRegisterMessage() {
        try {
            JSONObject payload = new JSONObject();
            payload.put("pairingType", "PROMPT");
            if (webOsClientKey != null && !webOsClientKey.isEmpty()) {
                payload.put("client-key", webOsClientKey);
            }

            JSONObject manifest = new JSONObject();
            manifest.put("manifestVersion", 1);
            manifest.put("appVersion", "1.0");
            manifest.put("permissions", new JSONArray()
                    .put("CONTROL_POWER")
                    .put("READ_CURRENT_CHANNEL")
                    .put("READ_POWER_STATE"));
            payload.put("manifest", manifest);

            JSONObject message = new JSONObject();
            message.put("id", "register_0");
            message.put("type", "register");
            message.put("payload", payload);
            return message;
        } catch (JSONException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private JSONObject buildRequestMessage(String requestId, String uri, JSONObject requestPayload) {
        try {
            JSONObject message = new JSONObject();
            message.put("id", requestId);
            message.put("type", "request");
            message.put("uri", uri);
            if (requestPayload != null) {
                message.put("payload", requestPayload);
            }
            return message;
        } catch (JSONException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
