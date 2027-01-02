package in.rahulojha.urlshortner.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import in.rahulojha.urlshortner.dto.DashboardPage;
import in.rahulojha.urlshortner.entity.User;
import in.rahulojha.urlshortner.exception.InvalidFieldsException;
import in.rahulojha.urlshortner.repository.DashboardRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

@SecurityRequirement(name = "bearer")
@RestController
@RequiredArgsConstructor
public class DashboardController {
    private static final Set<String> SORT_FIELDS = Set.of("createdAt", "shortKey", "clickCount", "destinationUrl");
    private final DashboardRepository dashboard;

    @GetMapping("/api/my-urls")
    public DashboardPage links(@AuthenticationPrincipal User owner,
                               @RequestParam(defaultValue = "0") int page,
                               @RequestParam(defaultValue = "10") int size,
                               @RequestParam(defaultValue = "") String search,
                               @RequestParam(defaultValue = "createdAt") String sort,
                               @RequestParam(defaultValue = "desc") String direction) {
        Map<String, String> errors = new HashMap<>();
        if (size < 1 || size > 100) {
            errors.put("size", "Choose a page size between 1 and 100.");
        }
        if (page < 0 || (long) page * size > Integer.MAX_VALUE) {
            errors.put("page", "Choose a valid zero-based page number.");
        }
        if (!SORT_FIELDS.contains(sort)) {
            errors.put("sort", "Sort by createdAt, shortKey, clickCount or destinationUrl.");
        }
        var order = Sort.Direction.fromOptionalString(direction);
        if (order.isEmpty()) {
            errors.put("direction", "Choose asc or desc.");
        }
        InvalidFieldsException.throwIfInvalid(errors);

        Sort stableSort = Sort.by(order.orElseThrow(), sort, "id");
        var results = dashboard.search(owner.getId(), search.strip(), PageRequest.of(page, size, stableSort));
        return new DashboardPage(results.getContent(), results.getTotalPages(), results.getTotalElements());
    }
}
