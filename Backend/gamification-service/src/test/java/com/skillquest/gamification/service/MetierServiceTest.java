package com.skillquest.gamification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import com.skillquest.gamification.domain.MetierLevel;
import com.skillquest.gamification.dto.MetierDtos.MetierUpsert;
import com.skillquest.gamification.dto.MetierDtos.MetierView;
import com.skillquest.gamification.exception.ResourceNotFoundException;
import com.skillquest.gamification.support.IntegrationTestBase;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class MetierServiceTest extends IntegrationTestBase {

    @Autowired
    private MetierService metiers;

    @Test
    void createsFiltersUpdatesAndDeletesMetiers() {
        MetierView junior = metiers.create(new MetierUpsert("Développeur Backend", "Les bases", MetierLevel.DEBUTANT,
                0, List.of("1", " 2 ")));
        MetierView senior = metiers.create(new MetierUpsert("Développeur Backend", "Niveau avancé",
                MetierLevel.AVANCE, 500, null));

        assertThat(junior.courseIds()).containsExactly("1", "2");
        assertThat(senior.courseIds()).isEmpty();
        assertThat(metiers.list(null)).extracting(MetierView::level)
                .containsExactly(MetierLevel.DEBUTANT, MetierLevel.AVANCE);
        assertThat(metiers.list(MetierLevel.AVANCE)).singleElement()
                .satisfies(m -> assertThat(m.requiredXP()).isEqualTo(500));

        MetierView updated = metiers.update(junior.id(),
                new MetierUpsert("Développeur Backend", "Les bases", MetierLevel.DEBUTANT, 50, List.of("3")));
        assertThat(updated.courseIds()).containsExactly("3");
        assertThat(updated.requiredXP()).isEqualTo(50);

        metiers.delete(senior.id());
        assertThat(metiers.list(null)).hasSize(1);
    }

    @Test
    void rejectsUnknownMetier() {
        assertThatThrownBy(() -> metiers.delete(UUID.randomUUID())).isInstanceOf(ResourceNotFoundException.class);
    }
}
