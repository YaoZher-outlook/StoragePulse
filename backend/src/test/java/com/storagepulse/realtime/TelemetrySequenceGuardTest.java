package com.storagepulse.realtime;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class TelemetrySequenceGuardTest {
    @Test void dropsDuplicateAndOutOfOrderTelemetry() {
        TelemetrySequenceGuard guard = new TelemetrySequenceGuard();
        assertThat(guard.accept(7, 10)).isTrue();
        assertThat(guard.accept(7, 10)).isFalse();
        assertThat(guard.accept(7, 9)).isFalse();
        assertThat(guard.accept(7, 11)).isTrue();
        assertThat(guard.accept(8, 1)).isTrue();
    }
}
