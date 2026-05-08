package com.weather.example;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;

/** Keeps one baseline instrumentation test in renamed package. */
@RunWith(AndroidJUnit4.class)
public class ExampleInstrumentedTest {

    /** Verifies runtime package name matches requested application id. */
    @Test
    public void useAppContext() {
        Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("com.weather.example", appContext.getPackageName());
    }
}
