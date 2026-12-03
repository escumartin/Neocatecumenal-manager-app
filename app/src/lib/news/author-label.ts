import { newsText } from '@/i18n/es/news';
import type { NewsAuthor } from '@/lib/api/news-api';

export function authorLabel(author: NewsAuthor): string {
  if (author.kind === 'PARISH') {
    return newsText.author.parish;
  }
  return author.communityNumber === undefined
    ? newsText.author.community
    : newsText.author.communityNumber(author.communityNumber);
}
