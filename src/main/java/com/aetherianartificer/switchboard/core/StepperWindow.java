package com.aetherianartificer.switchboard.core;

/**
 * Which steps the stepper bar shows. A short flow shows every step; a long one shows a window of
 * {@code maxChips} around the current step with arrows for what lies beyond. A single step shows no bar.
 */
public record StepperWindow(boolean shown, int from, int to, boolean moreBefore, boolean moreAfter) {

    /**
     * @param total    steps in the flow
     * @param current  the step on screen, 0-based
     * @param maxChips how many step chips fit
     */
    public static StepperWindow of(int total, int current, int maxChips) {
        if (total <= 1) return new StepperWindow(false, 0, total, false, false);
        if (maxChips < 1) maxChips = 1;
        if (current < 0) current = 0;
        if (current >= total) current = total - 1;
        if (total <= maxChips) return new StepperWindow(true, 0, total, false, false);
        int from = Math.max(0, Math.min(current - maxChips / 2, total - maxChips));
        int to = from + maxChips;
        return new StepperWindow(true, from, to, from > 0, to < total);
    }
}
