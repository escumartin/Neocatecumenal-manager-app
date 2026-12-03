import type { Me } from '@/lib/api/session-api';

export type TabName = 'agenda' | 'noticias' | 'gestion' | 'comunidad' | 'cuenta';

export function navigationFor(role: Me['role'] | undefined) {
  const isAdministrator = role === 'ADMINISTRATOR';
  const isModerator = role === 'MODERATOR' || isAdministrator;
  const canSeeCommunity = role !== undefined;
  const tabs: TabName[] = isModerator
    ? ['agenda', 'noticias', 'gestion', 'comunidad', 'cuenta']
    : canSeeCommunity
      ? ['agenda', 'noticias', 'comunidad', 'cuenta']
      : ['cuenta'];
  return {
    tabs,
    firstTab: tabs[0],
    canCreateEvent: isModerator,
    canRequestBooking: isModerator,
    canSeeCommunity,
    canManageUsers: isModerator,
    canManageMembers: isModerator,
    canReviewPending: isAdministrator,
    canManageRooms: isAdministrator,
    canManageCommunities: isAdministrator,
    canManageNews: isModerator,
    canFilterNewsByAuthor: isAdministrator,
  };
}
