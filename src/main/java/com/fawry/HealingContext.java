package com.fawry;

import com.fawry.utilities.Log;

public class HealingContext {
    private static final ThreadLocal<Boolean> healingEnabled = ThreadLocal.withInitial(() -> true);

    public static void disableHealing() {
        healingEnabled.set(false);
        Log.info("🔴 Self-healing disabled");
    }

    public static void enableHealing() {
        healingEnabled.set(true);
        Log.info("🟢 Self-healing enabled");
    }

    public static boolean isHealingEnabled() {
        return healingEnabled.get();
    }

    /**
     * Initialize healing context from TestNG parameter
     * @param enableSelfHealing Parameter value from TestNG XML (typically "true" or "false")
     */
    public static void initializeFromParameter(String enableSelfHealing) {
        if (enableSelfHealing == null || enableSelfHealing.trim().isEmpty()) {
            // Default to enabled if not specified
            enableHealing();
            return;
        }

        String value = enableSelfHealing.trim().toLowerCase();
        if ("true".equals(value)) {
            enableHealing();
        } else if ("false".equals(value)) {
            disableHealing();
        } else {
            // Default to enabled for unknown values
            Log.info("⚠️ Unknown enableSelfHealing value: " + enableSelfHealing + ". Defaulting to enabled.");
            enableHealing();
        }
    }
}
