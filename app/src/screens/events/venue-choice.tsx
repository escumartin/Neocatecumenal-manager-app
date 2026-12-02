import type { VenuesStatus } from '@/hooks/venues/use-venues';
import { eventsText } from '@/i18n/es/events';
import type { Venue, VenueKind } from '@/lib/api/venues-api';
import { RoomChoice } from '@/screens/rooms/room-choice';

const TEXT = {
  loadingRooms: eventsText.venues.loading,
  roomsError: eventsText.venues.loadError,
  retry: eventsText.venues.retry,
  noRooms: eventsText.venues.none,
};

type Props = {
  title: string;
  status: VenuesStatus;
  venues: Venue[];
  selectedId: string | null;
  kinds?: VenueKind[];
  onSelect: (venueId: string) => void;
  onRetry: () => void;
};

export function VenueChoice({ title, status, venues, selectedId, kinds, onSelect, onRetry }: Props) {
  return (
    <RoomChoice
      title={title}
      text={TEXT}
      status={status}
      rooms={venues
        .filter((venue) => kinds === undefined || kinds.includes(venue.kind))
        .map((venue) => ({
          id: venue.id,
          name: `${eventsText.venues.kind[venue.kind]}: ${venue.name}`,
          active: venue.active,
        }))}
      selectedId={selectedId}
      onSelect={onSelect}
      onRetry={onRetry}
    />
  );
}
