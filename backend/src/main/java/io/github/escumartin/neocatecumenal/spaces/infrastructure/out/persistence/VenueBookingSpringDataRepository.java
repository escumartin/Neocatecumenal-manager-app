package io.github.escumartin.neocatecumenal.spaces.infrastructure.out.persistence;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface VenueBookingSpringDataRepository extends JpaRepository<VenueBookingEntity, UUID> {

    boolean existsByCommunityId(UUID communityId);

    @Query("select b from VenueBookingEntity b where b.eventId = :eventId and b.status = 'CONFIRMED'")
    Optional<VenueBookingEntity> findConfirmedByEventId(@Param("eventId") UUID eventId);

    @Query("""
            select b from VenueBookingEntity b
            where b.venueId = :venueId and b.status = 'CONFIRMED' and b.firstDate <= :last and b.lastDate >= :first
            order by b.firstDate
            """)
    List<VenueBookingEntity> findOverlapping(@Param("venueId") UUID venueId, @Param("first") LocalDate first,
            @Param("last") LocalDate last);

    @Query("""
            select b from VenueBookingEntity b
            where b.venueId = :venueId and b.status = 'CONFIRMED' and b.firstDate <= :last and b.lastDate >= :first
              and b.eventId <> :excludedEventId
            order by b.firstDate
            """)
    List<VenueBookingEntity> findOverlappingExcluding(@Param("venueId") UUID venueId,
            @Param("first") LocalDate first, @Param("last") LocalDate last,
            @Param("excludedEventId") UUID excludedEventId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "delete from venue_booking where last_date < :date", nativeQuery = true)
    int deleteWithLastDateBefore(@Param("date") LocalDate date);
}
