package io.github.escumartin.neocatecumenal.agenda.infrastructure.out.persistence;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface EventSpringDataRepository extends JpaRepository<EventEntity, UUID> {

    @Query(value = "select count(*) > 0 from event e where e.community_id = :communityId or exists "
            + "(select 1 from event_participant p where p.event_id = e.id and p.community_id = :communityId)",
            nativeQuery = true)
    boolean existsByCommunityOrParticipant(@Param("communityId") UUID communityId);

    @Query(value = """
            select e.* from event e
            where (e.community_id = :communityId or exists
                    (select 1 from event_participant p where p.event_id = e.id and p.community_id = :communityId))
              and (case when e.end_date is null then e.event_date + coalesce(e.end_time, time '23:59:59')
                        else (e.end_date + 1)::timestamp end) > :now
            order by e.event_date + coalesce(e.start_time, time '00:00'), e.id
            """, countQuery = """
            select count(*) from event e
            where (e.community_id = :communityId or exists
                    (select 1 from event_participant p where p.event_id = e.id and p.community_id = :communityId))
              and (case when e.end_date is null then e.event_date + coalesce(e.end_time, time '23:59:59')
                        else (e.end_date + 1)::timestamp end) > :now
            """, nativeQuery = true)
    Page<EventEntity> findUpcoming(@Param("communityId") UUID communityId, @Param("now") LocalDateTime now,
            Pageable pageable);

    @Query(value = """
            select e.* from event e
            where e.series_id = :seriesId and e.event_date + coalesce(e.start_time, time '00:00') > :now
            order by e.event_date, e.id
            """, nativeQuery = true)
    List<EventEntity> findFutureInSeries(@Param("seriesId") UUID seriesId, @Param("now") LocalDateTime now);

    @Query("""
            select e.id from EventEntity e
            where e.type = 'CONVIVENCE' and e.communityId = :communityId and e.eventDate >= :first
              and e.eventDate < :next and e.id <> :excludedId
            order by e.eventDate
            """)
    List<UUID> findConvivenceIds(@Param("communityId") UUID communityId, @Param("first") LocalDate first,
            @Param("next") LocalDate next, @Param("excludedId") UUID excludedId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update event set created_by = null where created_by = :userId", nativeQuery = true)
    int clearCreator(@Param("userId") UUID userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "delete from event where coalesce(end_date, event_date) < :date", nativeQuery = true)
    int deleteEndedBefore(@Param("date") LocalDate date);
}
