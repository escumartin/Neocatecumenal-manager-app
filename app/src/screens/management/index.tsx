import { ScrollView } from 'react-native';
import { ListRow } from '@/components/ui/list-row';
import { ListSection } from '@/components/ui/list-section';
import { useSession } from '@/hooks/session/use-session';
import { navigationText } from '@/i18n/es/navigation';
import { navigationFor } from '@/lib/auth/navigation-permissions';

type Props = {
  onOpenUsers: () => void;
  onOpenRooms: () => void;
  onOpenVenues: () => void;
  onOpenCommunities: () => void;
  onOpenMembers: () => void;
  onOpenBookings: () => void;
};

export function ManagementMenu({ onOpenUsers, onOpenRooms, onOpenVenues, onOpenCommunities, onOpenMembers, onOpenBookings }: Props) {
  const { me } = useSession();
  const { canManageUsers, canManageMembers, canManageRooms, canManageCommunities, canRequestBooking } = navigationFor(me?.role);

  return (
    <ScrollView
      className="flex-1 bg-background"
      contentInsetAdjustmentBehavior="automatic"
      contentContainerClassName="p-4"
    >
      <ListSection>
        {canManageUsers ? (
          <ListRow title={navigationText.management.users} icon="person.2" onPress={onOpenUsers} />
        ) : null}
        {canManageMembers ? (
          <ListRow title={navigationText.management.members} icon="person.crop.rectangle" onPress={onOpenMembers} />
        ) : null}
        {canRequestBooking ? (
          <ListRow title={navigationText.management.bookings} icon="tray" onPress={onOpenBookings} />
        ) : null}
        {canManageRooms ? (
          <ListRow title={navigationText.management.rooms} icon="door.left.hand.open" onPress={onOpenRooms} />
        ) : null}
        {canManageRooms ? (
          <ListRow title={navigationText.management.venues} icon="building.2" onPress={onOpenVenues} />
        ) : null}
        {canManageCommunities ? (
          <ListRow title={navigationText.management.communities} icon="person.3" onPress={onOpenCommunities} />
        ) : null}
      </ListSection>
    </ScrollView>
  );
}
