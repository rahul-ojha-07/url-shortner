package in.rahulojha.urlshortner.repository;

import in.rahulojha.urlshortner.entity.ClickEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface ClickEventRepository extends JpaRepository<ClickEvent, Long> {
    @Query("""
            select e.clickedAt from ClickEvent e where e.urlMapping.id = ?1
            order by e.clickedAt desc, e.id desc limit 20
            """)
    List<Instant> latestClicks(Long mappingId);

    /**
     * Records database time without loading a mapping entity. The caller checks
     * the affected row count inside the same transaction as the counter update.
     */
    @Modifying
    @Query(value = """
            insert into click_event (url_mapping_id, clicked_at)
            select id, current_timestamp(6) from url_mapping where short_key = ?1
            """, nativeQuery = true)
    int insertForKey(String shortKey);
}
