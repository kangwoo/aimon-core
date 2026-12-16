package at.aimon.session.testkit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;

import at.aimon.core.agent.session.resume.InMemoryTurnResumeLedger;
import at.aimon.core.agent.session.resume.TurnResumeLedger;

@DisplayName("InMemoryTurnResumeLedger — the TurnResumeLedger contract")
class InMemoryTurnResumeLedgerContractTest extends AbstractTurnResumeLedgerContractTest {

    private TurnResumeLedger ledger;

    @BeforeEach
    void setUp() {
        ledger = new InMemoryTurnResumeLedger();
    }

    @Override
    protected TurnResumeLedger ledger() {
        return ledger;
    }
}
