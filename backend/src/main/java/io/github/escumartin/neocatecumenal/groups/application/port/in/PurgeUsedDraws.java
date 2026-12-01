package io.github.escumartin.neocatecumenal.groups.application.port.in;

public interface PurgeUsedDraws {

    PurgeReport purgeAll();

    record PurgeReport(int communities, int rows, int failed) {
    }
}
