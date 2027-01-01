package in.rahulojha.urlshortner.repository;

import in.rahulojha.urlshortner.entity.UrlMapping;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UrlRepository extends JpaRepository<UrlMapping, Long> {
    Optional<UrlMapping> findByShortKey(String shortKey);

    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<UrlMapping> findForRedirectByShortKey(String shortKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<UrlMapping> findByShortKeyAndUserId(String shortKey, Long userId);

    java.util.List<UrlMapping> findByUser(in.rahulojha.urlshortner.entity.User user);

    boolean existsByShortKey(String shortKey);

    @Modifying
    @Query("update UrlMapping m set m.clickCount = m.clickCount + 1 where m.shortKey = ?1")
    int incrementClickCount(String shortKey);
}
