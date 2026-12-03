package io.github.escumartin.neocatecumenal.spaces.infrastructure.out.persistence;

import io.github.escumartin.neocatecumenal.spaces.domain.VenueKind;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface VenueSpringDataRepository extends JpaRepository<VenueEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from VenueEntity v where v.id = :id")
    Optional<VenueEntity> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from VenueEntity v where v.id = :id")
    Optional<VenueEntity> findByIdForBooking(@Param("id") UUID id);

    @Query("select v from VenueEntity v where v.active = true order by lower(v.name), v.id")
    List<VenueEntity> findAllActive();

    @Query("select count(v) > 0 from VenueEntity v where v.active = true and v.kind = :kind and lower(v.name) = lower(:name)")
    boolean existsActiveByKindAndName(@Param("kind") VenueKind kind, @Param("name") String name);
}
