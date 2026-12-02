package io.github.escumartin.neocatecumenal.agenda.domain;

public sealed interface EventContent permits EucharistContent, WordContent, ConvivenceContent, PassageContent {
}
