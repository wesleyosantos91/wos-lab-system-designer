package io.github.wesleyosantos91.shared.correlation;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CorrelationContextTest {

    @Test
    void newRootGeneratesSameIdForCorrelationCausationAndTrace() {
        CorrelationContext context = CorrelationContext.newRoot();

        assertThat(context.correlationId())
                .isEqualTo(context.causationId())
                .isEqualTo(context.traceId())
                .isNotBlank();
    }

    @Test
    void newRootGeneratesDifferentIdsAcrossCalls() {
        CorrelationContext first = CorrelationContext.newRoot();
        CorrelationContext second = CorrelationContext.newRoot();

        assertThat(first.correlationId()).isNotEqualTo(second.correlationId());
    }

    @Test
    void exposesFieldsProvidedToTheConstructor() {
        CorrelationContext context = new CorrelationContext("corr-1", "cause-1", "trace-1");

        assertThat(context.correlationId()).isEqualTo("corr-1");
        assertThat(context.causationId()).isEqualTo("cause-1");
        assertThat(context.traceId()).isEqualTo("trace-1");
    }

    @Test
    void newRootWithCorrelationIdReusesItForCorrelationAndTraceButGeneratesFreshCausationId() {
        CorrelationContext context = CorrelationContext.newRoot("incoming-correlation-id");

        assertThat(context.correlationId()).isEqualTo("incoming-correlation-id");
        assertThat(context.traceId()).isEqualTo("incoming-correlation-id");
        assertThat(context.causationId())
                .isNotBlank()
                .isNotEqualTo("incoming-correlation-id");
    }

    @Test
    void newRootWithBlankOrNullCorrelationIdFallsBackToGeneratedRoot() {
        CorrelationContext fromNull = CorrelationContext.newRoot(null);
        CorrelationContext fromBlank = CorrelationContext.newRoot("   ");

        assertThat(fromNull.correlationId()).isEqualTo(fromNull.causationId()).isEqualTo(fromNull.traceId());
        assertThat(fromBlank.correlationId()).isEqualTo(fromBlank.causationId()).isEqualTo(fromBlank.traceId());
        assertThat(fromNull.correlationId()).isNotEqualTo(fromBlank.correlationId());
    }
}
