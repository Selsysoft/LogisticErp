package org.ece.blackrose.common.completeness;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompletenessRuleSettingRepository
    extends JpaRepository<CompletenessRuleSetting, UUID> {}
