# Contrato interno: raíz del módulo `community`

**Feature**: `008-noticias` | **Plan**: [plan.md](../plan.md) | **Research**: [research.md](../research.md) R2

Cambio aditivo en el paquete raíz `io.github.escumartin.neocatecumenal.community`, el único visible desde `news`.

## Evento `CommunityDeleted`

```java
public record CommunityDeleted(UUID communityId) {
}
```

- Lo publica `DeleteCommunityService.delete` por `CommunityEvents.publish(CommunityDeleted)` después de
  `communities.delete(id)` y `catalog.remove(id)`, dentro de la misma transacción.
- Lo consume `news` con `@EventListener` síncrono (`CommunityDeletedListener` en `news.infrastructure.in.events`), que
  llama a `DeleteCommunityNews.deleteFor`. Si falla, se revierte el borrado de la comunidad.
- Contiene solo el id. Sin datos personales.

## Lo que no cambia

`CommunityApi` (`roster`, `communityOfMember`), `MemberDeleted`, `MemberTransferred` y las dependencias declaradas de `community`
(`identity`, `spaces`, `agenda`, `generated`). `community` no depende de `news`.
