package com.ticketvault.repository;

import com.ticketvault.domain.IdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IdempotencyRepository
        extends JpaRepository<IdempotencyRecord, String> { }
