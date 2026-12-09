package org.camelia.studio.gachamelia.services;

import org.camelia.studio.gachamelia.api.dto.ApiProgressionSettings;
import org.junit.jupiter.api.Test;

import java.util.List;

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

    @Test
    void onlyRanksAmongTheFiveTiersEarnXpStaffRankIncluded() {
        var settings = new ApiProgressionSettings(List.of(1L, 7L, 3L, 4L, 5L), List.of(10L, 10L, 10L, 10L), List.of(20, 40, 60, 80),
                100, 7, 15, 5, List.of("111"), List.of("222"), null);
        assertThat(settings.progresses(7L)).isTrue();
        assertThat(settings.progresses(2L)).isFalse();
    }
}
