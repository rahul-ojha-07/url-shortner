package in.rahulojha.urlshortner.repository;

import in.rahulojha.urlshortner.entity.UrlMapping;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UrlRepository extends JpaRepository<UrlMapping, Long> {
    Optional<UrlMapping> findByShortKey(String shortKey);

    java.util.List<UrlMapping> findByUser(in.rahulojha.urlshortner.entity.User user);

    boolean existsByShortKey(String shortKey);
}
