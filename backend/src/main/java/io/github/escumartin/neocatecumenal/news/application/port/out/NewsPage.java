package io.github.escumartin.neocatecumenal.news.application.port.out;

import io.github.escumartin.neocatecumenal.news.domain.News;
import java.util.List;

public record NewsPage(List<News> items, int page, int size, long totalItems) {
}
