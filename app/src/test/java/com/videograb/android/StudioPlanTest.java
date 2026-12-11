package com.videograb.android;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class StudioPlanTest {
    @Test
    public void qualityPresetsMapToExpectedCrfValues() {
        assertEquals(28, new StudioPlan(0, 1000, 0, 50, 50, 50, 100, 0, 0).crf());
        assertEquals(23, new StudioPlan(0, 1000, 0, 50, 50, 50, 100, 0, 1).crf());
        assertEquals(18, new StudioPlan(0, 1000, 0, 50, 50, 50, 100, 0, 2).crf());
    }

    @Test
    public void legacyConstructorKeepsBalancedPreset() {
        assertEquals(23, new StudioPlan(0, 1000, 0, 50, 50, 50, 100, 0).crf());
    }

    @Test
    public void filterIncludesCropRotationAndColorAdjustments() {
        String filter = new StudioPlan(0, 1000, 2, 60, 55, 45, 100, 1).filter();
        assertTrue(filter.contains("transpose=1"));
        assertTrue(filter.contains("crop="));
        assertTrue(filter.contains("eq="));
    }

    @Test
    public void invalidQualityIsRejected() {
        try {
            new StudioPlan(0, 1000, 0, 50, 50, 50, 100, 0, 3);
            fail("Expected invalid quality to be rejected");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }
}
