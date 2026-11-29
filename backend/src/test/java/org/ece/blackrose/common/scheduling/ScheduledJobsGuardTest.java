package org.ece.blackrose.common.scheduling;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Çok örnekli kurulumda bir iş iki kez çalışmasın: {@code @Scheduled} yöntemi olan her sınıf {@link
 * JobLock} taşır. Yalnız örnek başına çalışması gereken işler (kendi sağlık ölçümü) ayrık tutulur.
 */
class ScheduledJobsGuardTest {

  /** Her örnek kendi bağımlılıklarını ölçer; kilitlenirse diğer örnek eski sonuç gösterir. */
  private static final Set<String> PER_INSTANCE =
      Set.of("org.ece.blackrose.saas.service.DependencyHealth");

  @Test
  void herZamanlanmisIsKilitliCalisir() throws Exception {
    ClassPathScanningCandidateComponentProvider scanner =
        new ClassPathScanningCandidateComponentProvider(false);
    scanner.addIncludeFilter(new AnnotationTypeFilter(Component.class));
    List<String> scheduled = new ArrayList<>();
    List<String> unlocked = new ArrayList<>();
    for (BeanDefinition definition : scanner.findCandidateComponents("org.ece.blackrose")) {
      Class<?> type = Class.forName(definition.getBeanClassName());
      boolean hasScheduled =
          Arrays.stream(type.getDeclaredMethods())
              .anyMatch((Method m) -> m.isAnnotationPresent(Scheduled.class));
      if (!hasScheduled) {
        continue;
      }
      scheduled.add(type.getName());
      boolean locked =
          Arrays.stream(type.getDeclaredFields())
              .map(Field::getType)
              .anyMatch(JobLock.class::isAssignableFrom);
      if (!locked && !PER_INSTANCE.contains(type.getName())) {
        unlocked.add(type.getName());
      }
    }
    assertThat(scheduled).hasSizeGreaterThanOrEqualTo(7);
    assertThat(unlocked).isEmpty();
  }
}
