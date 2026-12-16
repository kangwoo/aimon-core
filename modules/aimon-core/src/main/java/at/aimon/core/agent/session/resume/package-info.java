/**
 * Where turns a shutdown cut wait to be continued: the {@link at.aimon.core.agent.session.resume.TurnResumeLedger}
 * SPI, its entry {@link at.aimon.core.agent.session.resume.TurnResumeEntry}, and an in-memory implementation for tests.
 * The resumer that reads it is {@code aimon-session-routing}'s {@code TurnResumer}.
 *
 * <h2>Why this lives in aimon-core</h2>
 *
 * <p>
 * The same reason the other session SPIs do ({@code SessionInbox}, {@code IdempotencyStore}, {@code WakeLedger}): the
 * backends that implement a shared ledger depend on core and not on the routing module. Design
 * {@code docs/design/session/turn-resume.md} §5.1.
 */
package at.aimon.core.agent.session.resume;
