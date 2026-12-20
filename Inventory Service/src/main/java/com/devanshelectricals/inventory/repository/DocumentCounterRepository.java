package com.devanshelectricals.inventory.repository;

import com.devanshelectricals.inventory.entity.DocumentCounter;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface DocumentCounterRepository extends JpaRepository<DocumentCounter, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM DocumentCounter c WHERE c.seriesKey = :key")
    Optional<DocumentCounter> findForUpdate(@Param("key") String key);

    /** Creates the series row if missing; a concurrent insert of the same key is a harmless no-op. */
    @Modifying
    @Query(value = "INSERT INTO document_counters (series_key, last_number) VALUES (:key, 0) ON CONFLICT (series_key) DO NOTHING",
            nativeQuery = true)
    void createIfMissing(@Param("key") String key);
}
