package at.aimon.core.agent.session.resume;

/**
 * The execution attributes a resume turn carries (design {@code docs/design/session/turn-resume.md} §6.4). The resumer
 * in {@code aimon-session-routing} writes them; the executor reads {@link #EXPECT}. A host tells a resume turn apart by
 * {@link #REASON}, which reaches hooks ({@code HookContext.getExecutionAttributes()}) and tools — a {@code PreToolHook}
 * can block a tool that should not run unattended. An {@code AskPromptHandler} cannot see it: it receives only the
 * prompt text.
 */
public final class TurnResumeAttributes {

    /** Why the turn being resumed was cut, as an {@code InterruptReason} name. */
    public static final String REASON = "aimon.resume.reason";

    /** How many resumes in a row this one is, as a decimal string: 1 for the first. */
    public static final String CHAIN = "aimon.resume.chain";

    /**
     * The {@code SessionOpenTurn} token the resumer checked. The executor runs the turn only if the session's open turn
     * still has this token when the turn starts; otherwise it ends at once without touching the session (§6.3).
     */
    public static final String EXPECT = "aimon.resume.expect";

    private TurnResumeAttributes() {
    }
}
