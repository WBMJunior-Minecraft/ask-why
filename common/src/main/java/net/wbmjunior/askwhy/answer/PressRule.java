package net.wbmjunior.askwhy.answer;

/** What a fresh press of the Ask Why key does while an answer is still on screen. Kept apart from the client so the self-test can check it. */
public final class PressRule {
    private PressRule() {}

    /**
     * True when the press should open the details of the answer on screen instead of asking again:
     * the panel is still up, it isn't open yet, it hides some lines, and the player still looks at what they asked about.
     */
    public static boolean opensDetails(boolean panelUp, boolean alreadyOpen, boolean hidesLines, boolean lookedAway) {
        return panelUp && !alreadyOpen && hidesLines && !lookedAway;
    }
}
