package in.rahulojha.urlshortner.repository;

import in.rahulojha.urlshortner.entity.ClickEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import in.rahulojha.urlshortner.dto.AnalyticsResponse.DeviceCount;
import java.time.Instant;
import java.util.List;

@Repository
public interface ClickEventRepository extends JpaRepository<ClickEvent, Long> {
    @Query("""
            select e.clickedAt from ClickEvent e where e.urlMapping.id = ?1
            order by e.clickedAt desc, e.id desc limit 20
            """)
    List<Instant> latestClicks(Long mappingId);

    @Query("""
            select coalesce(e.device, 'UNKNOWN') as device, count(e) as total
            from ClickEvent e where e.urlMapping.id = ?1 group by e.device
            """)
    List<DeviceCount> deviceCounts(Long mappingId);
}
