package org.camelia.studio.gachamelia.services;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class XpAwardServiceTest {
    @Test
    void sendsTheTrimmedDisplayNameOnlyWhenTheApiAcceptsIt() {
        assertThat(XpAwardService.displayName("  Astrée ")).isEqualTo("Astrée");
        assertThat(XpAwardService.displayName("   ")).isNull();
        assertThat(XpAwardService.displayName(null)).isNull();
        assertThat(XpAwardService.displayName("🌙".repeat(100))).isEqualTo("🌙".repeat(100));
        assertThat(XpAwardService.displayName("a".repeat(101))).isNull();
    }
}
