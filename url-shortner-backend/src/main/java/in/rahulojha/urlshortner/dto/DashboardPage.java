package in.rahulojha.urlshortner.dto;

import java.util.List;

public record DashboardPage(List<DashboardLink> content, int totalPages, long totalElements) {}
