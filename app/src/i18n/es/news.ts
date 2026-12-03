export const newsText = {
  author: {
    parish: 'Parroquia',
    community: 'Comunidad',
    communityNumber(number: number) {
      return `Comunidad ${number}`;
    },
  },
  list: {
    loading: 'Cargando noticias…',
    loadError: 'No hemos podido cargar las noticias.',
    retry: 'Reintentar',
    empty: 'Todavía no hay noticias.',
    create: 'Nueva noticia',
    loadMore: 'Ver más noticias',
    loadingMore: 'Cargando más noticias…',
    loadMoreError: 'No hemos podido cargar más noticias.',
    rowLabel(parts: { title: string; author: string; published: string; edited: boolean; excerpt: string }) {
      return [parts.title, parts.author, parts.published, parts.edited ? 'Editada' : undefined, parts.excerpt]
        .filter(Boolean)
        .join(', ');
    },
  },
  card: {
    edited: 'Editada',
  },
  detail: {
    loading: 'Cargando la noticia…',
    loadError: 'No hemos podido cargar la noticia.',
    retry: 'Reintentar',
    notFound: 'Esta noticia ya no existe.',
    edited(moment: string) {
      return `Editada el ${moment}`;
    },
    edit: 'Editar noticia',
    delete: 'Borrar noticia',
  },
  delete: {
    title(newsTitle: string) {
      return `¿Borrar «${newsTitle}»?`;
    },
    warning: 'La noticia se borra para siempre.',
    keep: 'Conservar la noticia',
    confirm: 'Borrar la noticia',
    deleting: 'Borrando…',
  },
  filter: {
    title: 'Autor',
    all: 'Todas',
  },
  form: {
    createTitle: 'Nueva noticia',
    editTitle: 'Editar noticia',
    loading: 'Cargando el formulario…',
    forbidden: 'No tienes permiso para gestionar noticias.',
    title: 'Título',
    body: 'Texto de la noticia',
    author: 'Publicar como',
    privacyWarning: 'No incluyas datos personales: la noticia la puede leer cualquier persona, sin iniciar sesión.',
    submit: 'Publicar la noticia',
    save: 'Guardar los cambios',
    submitting: 'Enviando…',
    changed:
      'Alguien ha cambiado esta noticia mientras la editabas. Hemos cargado la versión actual: revisa los textos y vuelve a guardar.',
    fieldErrors: {
      TITLE_REQUIRED: 'Escribe el título de la noticia.',
      TITLE_TOO_LONG: 'El título es demasiado largo (máximo 120 caracteres).',
      TITLE_INVALID: 'El título contiene caracteres no válidos.',
      BODY_REQUIRED: 'Escribe el texto de la noticia.',
      BODY_TOO_LONG: 'El texto es demasiado largo (máximo 4000 caracteres).',
      BODY_INVALID: 'El texto contiene caracteres no válidos.',
      COMMUNITY_REQUIRED: 'Elige la comunidad que publica la noticia.',
      COMMUNITY_NOT_FOUND: 'La comunidad elegida no existe.',
      COMMUNITY_DEACTIVATED: 'La comunidad elegida está desactivada.',
      FIELD_NOT_ALLOWED: 'Hay un dato que no corresponde a una noticia de la parroquia.',
    } as Record<string, string>,
  },
  errors: {
    FORBIDDEN: 'No tienes permiso para hacer esto.',
    NOT_FOUND: 'Esta noticia ya no existe.',
    CONCURRENT_MODIFICATION:
      'Alguien ha cambiado esta noticia mientras la editabas. Ábrela de nuevo para ver los cambios.',
    UNKNOWN: 'No hemos podido completar la operación. Inténtalo de nuevo en unos minutos.',
  } as Record<string, string>,
  publicHome: {
    title: 'Noticias de la parroquia',
    logIn: 'Iniciar sesión',
  },
};
