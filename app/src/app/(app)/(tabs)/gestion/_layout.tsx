import { Stack } from 'expo-router';
import { navigationText } from '@/i18n/es/navigation';
import { detailStackOptions, formSheetOptions, tabStackOptions } from '@/lib/navigation/stack-options';

export const unstable_settings = { initialRouteName: 'index' };

export default function GestionLayout() {
  return (
    <Stack screenOptions={tabStackOptions}>
      <Stack.Screen name="index" options={{ title: navigationText.tabs.gestion }} />
      <Stack.Screen
        name="reservas/index"
        options={{
          ...detailStackOptions,
          title: navigationText.management.bookings,
        }}
      />
      <Stack.Screen
        name="reservas/pendientes"
        options={{
          ...detailStackOptions,
          title: navigationText.pendingRequests,
        }}
      />
      <Stack.Screen name="reservas/nueva" options={formSheetOptions(navigationText.newBooking)} />
      <Stack.Screen
        name="salones"
        options={{
          ...detailStackOptions,
          title: navigationText.management.rooms,
        }}
      />
      <Stack.Screen
        name="lugares"
        options={{
          ...detailStackOptions,
          title: navigationText.management.venues,
        }}
      />
      <Stack.Screen
        name="usuarios/index"
        options={{
          ...detailStackOptions,
          title: navigationText.management.users,
        }}
      />
      <Stack.Screen
        name="comunidades/index"
        options={{
          ...detailStackOptions,
          title: navigationText.management.communities,
        }}
      />
      <Stack.Screen name="comunidades/nueva" options={formSheetOptions(navigationText.newCommunity)} />
      <Stack.Screen name="comunidades/[communityId]" options={formSheetOptions(navigationText.editCommunity)} />
      <Stack.Screen name="comunidades/responsable" options={formSheetOptions(navigationText.communityResponsible)} />
      <Stack.Screen
        name="hermanos/index"
        options={{
          ...detailStackOptions,
          title: navigationText.management.members,
        }}
      />
      <Stack.Screen name="hermanos/nuevo" options={formSheetOptions(navigationText.newMember)} />
      <Stack.Screen name="hermanos/[memberId]" options={formSheetOptions(navigationText.editMember)} />
      <Stack.Screen name="hermanos/contacto" options={formSheetOptions(navigationText.memberContact)} />
      <Stack.Screen name="hermanos/vincular" options={formSheetOptions(navigationText.memberLink)} />
      <Stack.Screen name="hermanos/conyuge" options={formSheetOptions(navigationText.memberMarriage)} />
      <Stack.Screen name="hermanos/trasladar" options={formSheetOptions(navigationText.memberTransfer)} />
      <Stack.Screen name="hermanos/copia" options={formSheetOptions(navigationText.memberDataExport)} />
      <Stack.Screen name="usuarios/nuevo" options={formSheetOptions(navigationText.newUser)} />
      <Stack.Screen name="usuarios/[userId]" options={formSheetOptions(navigationText.editUser)} />
      <Stack.Screen
        name="usuarios/creado"
        options={{
          ...formSheetOptions(navigationText.createdUser),
          headerLeft: undefined,
        }}
      />
    </Stack>
  );
}
