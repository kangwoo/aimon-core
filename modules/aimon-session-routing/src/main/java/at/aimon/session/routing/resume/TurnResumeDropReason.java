package at.aimon.session.routing.resume;

/**
 * Why a {@link TurnResumer} gave up on a ledger entry without resuming it (turn-resume design §6.2, §9).
 */
public enum TurnResumeDropReason {
    /** Cut longer ago than {@code TurnResumePolicy.getMaxAge()} — or a submitted resume whose outcome never came. */
    TOO_OLD,
    /** Submitted {@code TurnResumePolicy.getMaxAttempts()} times without running. */
    MAX_ATTEMPTS,
    /** The turn being resumed was itself a resume as many times as {@code TurnResumePolicy.getMaxChain()} allows. */
    MAX_CHAIN,
    /** The session's record is gone, unbound, or bound to another agent. */
    NO_RECORD,
    /** The agent's definition is gone, or its {@code resume-on-restart} is {@code false}. */
    AGENT_OPTED_OUT,
    /** The session has no open turn any more: the turn finished, or was rewound. */
    TURN_FINISHED,
    /** The session's open turn was interrupted for another reason since — another turn ran, or a person stopped it. */
    SUPERSEDED,
    /** Neither the turn's options nor the session's record name a principal to run the resume as. */
    NO_PRINCIPAL
}
