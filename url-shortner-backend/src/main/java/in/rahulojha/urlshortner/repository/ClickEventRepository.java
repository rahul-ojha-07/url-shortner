package in.rahulojha.urlshortner.repository;

import in.rahulojha.urlshortner.entity.ClickEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface ClickEventRepository extends JpaRepository<ClickEvent, Long> {
    @Modifying
    @Query(value = """
            insert into click_event (url_mapping_id, clicked_at)
            select id, current_timestamp(6) from url_mapping where short_key = ?1
            """, nativeQuery = true)
    int insertForKey(String shortKey);
}
