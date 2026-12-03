package io.github.escumartin.neocatecumenal.news.application.port.in;

import java.util.List;

public record NewsSummaryPage(List<NewsSummaryView> items, int page, int size, long totalItems) {
}
