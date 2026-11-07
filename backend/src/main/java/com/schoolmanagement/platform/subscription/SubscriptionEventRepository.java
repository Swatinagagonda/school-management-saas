package com.schoolmanagement.platform.subscription;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SubscriptionEventRepository extends JpaRepository<SubscriptionEvent, Long> {

    List<SubscriptionEvent> findBySchoolIdOrderByDoneAtDescIdDesc(Long schoolId);
}
