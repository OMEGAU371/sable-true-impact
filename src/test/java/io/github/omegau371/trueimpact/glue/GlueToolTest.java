package io.github.omegau371.trueimpact.glue;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GlueToolTest {
    private static final GlueSettings.Range RANGE = new GlueSettings.Range(100, 1000);
    private static final GlueRule OLD = new GlueRule(false, 1123, GlueRule.ALL);

    @Test void editingTypesCanKeepAnOldThresholdWithoutAllowingNewOutOfRangeValues() {
        var edit = new GlueTool.RuleEdit(OLD, RANGE, 200);
        assertTrue(edit.accepts(OLD, new GlueRule(false, 1123, GlueRule.SHEAR), RANGE, 200));
        assertFalse(edit.accepts(OLD, new GlueRule(false, 1124, GlueRule.SHEAR), RANGE, 200));
        assertFalse(edit.accepts(OLD, new GlueRule(false, 99, GlueRule.SHEAR), RANGE, 200));
        assertTrue(edit.accepts(OLD, new GlueRule(false, 100, GlueRule.ALL), RANGE, 200));
        assertTrue(edit.accepts(OLD, new GlueRule(false, 1000, GlueRule.ALL), RANGE, 200));
        assertTrue(edit.accepts(OLD, GlueRule.DEFAULT, RANGE, 200));
    }

    @Test void savingRequiresTheOriginalTubeRuleRangeAndTimeWindow() {
        var edit = new GlueTool.RuleEdit(OLD, RANGE, 200);
        var next = new GlueRule(false, 500, GlueRule.ALL);
        assertTrue(edit.accepts(OLD, next, RANGE, 199));
        assertFalse(edit.accepts(GlueRule.DEFAULT, next, RANGE, 199));
        assertFalse(edit.accepts(OLD, next, new GlueSettings.Range(100, 900), 199));
        assertFalse(edit.accepts(OLD, next, new GlueSettings.Range(101, 1000), 199));
        assertFalse(edit.accepts(OLD, next, RANGE, 201));
    }
}
