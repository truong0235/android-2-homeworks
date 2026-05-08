package com.weather.example;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Keeps one baseline unit test in renamed package. */
public class ExampleUnitTest {

    /** Verifies local test pipeline still executes after project refactor. */
    @Test
    public void addition_isCorrect() {
        assertEquals(4, 2 + 2);
    }
}
