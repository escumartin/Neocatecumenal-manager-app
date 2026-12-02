import { useState } from 'react';
import { Keyboard, View } from 'react-native';
import { Button } from '@/components/ui/button';
import { DateField } from '@/components/ui/date-field';
import { FormField } from '@/components/ui/form-field';
import { FormScroll } from '@/components/ui/form-scroll';
import { Input } from '@/components/ui/input';
import { ListSection } from '@/components/ui/list-section';
import { RadioSection } from '@/components/ui/radio-section';
import { StateView } from '@/components/ui/state-view';
import { SwitchRow } from '@/components/ui/switch-row';
import { Text } from '@/components/ui/text';
import { useCommunities } from '@/hooks/communities/use-communities';
import { useCreateEvent } from '@/hooks/events/use-create-event';
import { useUpdateEvent } from '@/hooks/events/use-update-event';
import { useRooms } from '@/hooks/rooms/use-rooms';
import { useCurrentUser } from '@/hooks/session/use-current-user';
import { useVenues } from '@/hooks/venues/use-venues';
import { communitiesText } from '@/i18n/es/communities';
import { eventsText, messageForEventFailure } from '@/i18n/es/events';
import { eventsApi } from '@/lib/api';
import { hapticFailure, hapticSuccess } from '@/lib/haptics';
import { startOfDay } from '@/lib/bookings/date-value';
import {
  EVENT_FORM_TYPES,
  dayNotAllowedKey,
  fieldsFor,
  findEventFormProblem,
  isWeekendEvent,
  toCreateInput,
  toEventFormValues,
  toUpdateInput,
  type EventFormProblem,
  type EventFormSelection,
  type EventModality,
  type EventPlaceKind,
} from '@/lib/events/event-form-rules';
import type { AgendaEvent, EditScope, EventResult, EventType, EventsApi } from '@/lib/api/events-api';
import type { CommunitiesApi } from '@/lib/api/communities-api';
import type { RoomsApi } from '@/lib/api/rooms-api';
import type { VenuesApi } from '@/lib/api/venues-api';
import { FieldProblem } from '@/screens/bookings/field-problem';
import { RoomChoice } from '@/screens/rooms/room-choice';
import { fieldHint } from '@/screens/bookings/field-hint';
import { CommunityPicker } from '@/screens/users/community-picker';
import { ParticipantsPicker } from './participants-picker';
import { VenueChoice } from './venue-choice';

type Problem = { field: EventFormProblem['field'] | null; message: string; existingEventId?: string };

const TITLE_MAX_LENGTH = 120;
const READINGS_MAX_LENGTH = 1000;
const BODY_MAX_LENGTH = 2000;
const EVENT_TYPE_OPTIONS = EVENT_FORM_TYPES.map((value) => ({ value, label: eventsText.types[value] }));
const MODALITY_OPTIONS = (['ONE_DAY', 'WEEKEND'] as const).map((value) => ({
  value,
  label: eventsText.modality[value],
}));
const PLACE_OPTIONS = [
  { value: 'NONE' as const, label: eventsText.create.placeNone },
  { value: 'ROOM' as const, label: eventsText.create.placeRoom },
  { value: 'VENUE' as const, label: eventsText.create.placeVenue },
];
const SCOPE_OPTIONS = (['OCCURRENCE', 'SERIES'] as const).map((value) => ({
  value,
  label: eventsText.series.scope[value],
}));
const BOTTOM_PROBLEM_FIELDS: (EventFormProblem['field'] | null)[] = [
  null,
  'room',
  'venue',
  'community',
  'participants',
  'holder',
];

type Props = {
  api?: EventsApi;
  roomsApi?: RoomsApi;
  venuesApi?: VenuesApi;
  communitiesApi?: CommunitiesApi;
  event?: AgendaEvent;
  onSaved?: (event: AgendaEvent) => void;
  onOpenEvent?: (eventId: string) => void;
};

function placeKindOf(event: AgendaEvent | undefined): EventPlaceKind {
  if (event?.place === undefined) {
    return 'NONE';
  }
  return event.place.kind === 'ROOM' ? 'ROOM' : 'VENUE';
}

export function EventFormScreen({
  api = eventsApi,
  roomsApi,
  venuesApi,
  communitiesApi,
  event,
  onSaved,
  onOpenEvent,
}: Props) {
  const editing = event !== undefined;
  const { user, isModerator, canChooseCommunity } = useCurrentUser();
  const { status, rooms, reload } = useRooms(roomsApi, isModerator);
  const venueState = useVenues(venuesApi, isModerator);
  const { communities } = useCommunities(communitiesApi, canChooseCommunity);
  const { submitting: creating, create } = useCreateEvent(api);
  const { submitting: updating, update } = useUpdateEvent(api);
  const [type, setType] = useState<EventType>(event?.type ?? EVENT_FORM_TYPES[0]);
  const [title, setTitle] = useState(event?.title ?? '');
  const [placeKind, setEventPlaceKind] = useState<EventPlaceKind>(placeKindOf(event));
  const [roomId, setRoomId] = useState<string | null>(
    event?.roomId ?? (event?.place?.kind === 'ROOM' ? event.place.id : null),
  );
  const [venueId, setVenueId] = useState<string | null>(
    event?.place !== undefined && event.place.kind !== 'ROOM' ? event.place.id : null,
  );
  const [communityId, setCommunityId] = useState<string | null>(null);
  const [modality, setModality] = useState<EventModality>(event?.endDate ? 'WEEKEND' : 'ONE_DAY');
  const [date, setDate] = useState(event?.date ?? '');
  const [startTime, setStartTime] = useState(event?.startTime ?? '');
  const [endTime, setEndTime] = useState(event?.endTime ?? '');
  const [readings, setReadings] = useState(event?.readings ?? '');
  const [body, setBody] = useState(event?.body ?? '');
  const [price, setPrice] = useState(event?.price ?? '');
  const [chosenParticipants, setChosenParticipants] = useState<string[]>(
    event?.type === 'EUCHARIST' ? event.participantCommunityIds : [],
  );
  const [holderId, setHolderId] = useState<string | null>(null);
  const [repeats, setRepeats] = useState(false);
  const [repeatUntil, setRepeatUntil] = useState('');
  const [scope, setScope] = useState<EditScope>('OCCURRENCE');
  const [problem, setProblem] = useState<Problem | null>(null);
  const [saved, setSaved] = useState<AgendaEvent | null>(null);
  const submitting = creating || updating;
  const mustChooseCommunity = canChooseCommunity && !editing;
  const fields = fieldsFor(type, modality);
  const weekend = isWeekendEvent(type, modality);
  const lockedCommunityId = !canChooseCommunity && user !== null ? user.communityId : null;
  const participantIds =
    lockedCommunityId !== null && !chosenParticipants.includes(lockedCommunityId)
      ? [lockedCommunityId, ...chosenParticipants]
      : chosenParticipants;
  const placeChosen = placeKind !== 'NONE';
  const lockedSeries = editing && event.seriesId !== undefined;

  if (user === null) {
    return (
      <View className="flex-1 bg-background p-6">
        <StateView kind="loading" message={eventsText.create.loadingForm} />
      </View>
    );
  }

  if (!isModerator) {
    return (
      <View className="flex-1 bg-background p-6">
        <Text role="alert" accessibilityLiveRegion="assertive" className="text-destructive">
          {`⚠ ${eventsText.forbidden}`}
        </Text>
      </View>
    );
  }

  const problemOf = (field: EventFormProblem['field']) => (problem?.field === field ? problem.message : null);

  function toggleParticipant(id: string) {
    const next = participantIds.includes(id) ? participantIds.filter((other) => other !== id) : [...participantIds, id];
    setChosenParticipants(next);
    if (holderId !== null && !next.includes(holderId)) {
      setHolderId(null);
    }
  }

  async function submit() {
    const selection: EventFormSelection = {
      type,
      title,
      placeKind,
      roomId,
      venueId,
      communityId,
      date,
      startTime,
      endTime,
      readings,
      body,
      price,
      modality,
      participantIds,
      holderId,
      repeats,
      repeatUntil,
      editing,
    };
    const invalid = findEventFormProblem(selection, { mustChooseCommunity, lockedCommunityId });
    setSaved(null);
    if (invalid !== null) {
      const message =
        invalid.code === 'DAY_NOT_ALLOWED'
          ? eventsText.dayNotAllowed[dayNotAllowedKey(type, modality)]
          : eventsText.fieldErrors[invalid.code];
      setProblem({ field: invalid.field, message });
      hapticFailure();
      return;
    }
    setProblem(null);
    const values = toEventFormValues(selection);
    try {
      const result: EventResult | null = editing
        ? await update(event.id, toUpdateInput(values, event.version), lockedSeries ? scope : 'OCCURRENCE')
        : await create(toCreateInput(values));
      if (result === null) {
        return;
      }
      if (result.ok) {
        setSaved(result.event);
        hapticSuccess();
        onSaved?.(result.event);
      } else {
        setProblem({
          field: null,
          message: result.code === 'CONVIVENCE_MONTH_TAKEN' ? eventsText.monthTaken.message : messageForEventFailure(result),
          ...(result.existingEventId ? { existingEventId: result.existingEventId } : {}),
        });
        hapticFailure();
      }
    } catch {
      setProblem({ field: null, message: eventsText.errors.UNKNOWN });
      hapticFailure();
    }
  }

  const dateLabel =
    type === 'PASSAGE' ? eventsText.create.passageStart : weekend ? eventsText.create.weekendStart : eventsText.create.date;
  const submitLabel = editing ? eventsText.edit.submit : eventsText.create.submit;
  const showHolder = canChooseCommunity && !editing && type === 'EUCHARIST' && placeChosen && participantIds.length > 0;
  const placeRoomChoice = (
    <RoomChoice
      title={eventsText.create.room}
      text={eventsText.create}
      status={status}
      rooms={rooms}
      selectedId={roomId}
      onSelect={setRoomId}
      onRetry={() => void reload()}
    />
  );
  const venueChoice = (
    <VenueChoice
      title={eventsText.create.venue}
      status={venueState.status}
      venues={venueState.venues}
      selectedId={venueId}
      kinds={type === 'PASSAGE' ? ['HOTEL'] : undefined}
      onSelect={setVenueId}
      onRetry={() => void venueState.reload()}
    />
  );

  return (
    <FormScroll>
      <Text variant="title">{editing ? eventsText.edit.title : eventsText.create.title}</Text>
      {EVENT_FORM_TYPES.length > 1 && !editing ? (
        <RadioSection
          title={eventsText.create.type}
          options={EVENT_TYPE_OPTIONS}
          value={type}
          onChange={(next) => {
            setType(next);
            setProblem(null);
          }}
        />
      ) : null}
      {fields.includes('title') ? (
        <ListSection title={eventsText.create.eventTitle}>
          <FormField description={eventsText.create.titleWarning}>
            <Input
              accessibilityLabel={eventsText.create.eventTitle}
              accessibilityHint={fieldHint(eventsText.create.titleWarning, problemOf('title'))}
              invalid={problemOf('title') !== null}
              maxLength={TITLE_MAX_LENGTH}
              returnKeyType="done"
              onSubmitEditing={Keyboard.dismiss}
              value={title}
              onChangeText={setTitle}
            />
            <FieldProblem message={problemOf('title')} />
          </FormField>
        </ListSection>
      ) : null}
      {fields.includes('modality') && !editing ? (
        <RadioSection
          title={eventsText.modality.title}
          options={MODALITY_OPTIONS}
          value={modality}
          onChange={setModality}
        />
      ) : null}
      {fields.includes('participants') ? (
        <ParticipantsPicker
          selectedIds={participantIds}
          lockedId={lockedCommunityId}
          onToggle={toggleParticipant}
          api={communitiesApi}
        />
      ) : null}
      {type === 'WORD' && !lockedSeries ? placeRoomChoice : null}
      {type !== 'WORD' && !weekend ? (
        <RadioSection title={eventsText.create.place} options={PLACE_OPTIONS} value={placeKind} onChange={setEventPlaceKind} />
      ) : null}
      {type !== 'WORD' && !weekend && placeKind === 'ROOM' ? placeRoomChoice : null}
      {type !== 'WORD' && (weekend || placeKind === 'VENUE') ? venueChoice : null}
      {showHolder ? (
        <RadioSection
          title={eventsText.create.holder}
          options={communities
            .filter((community) => participantIds.includes(community.id))
            .map((community) => ({ value: community.id, label: communitiesText.option(community.number) }))}
          value={holderId}
          onChange={setHolderId}
        />
      ) : null}
      {lockedSeries ? (
        <RadioSection
          title={eventsText.series.scope.title}
          options={SCOPE_OPTIONS}
          value={scope}
          onChange={setScope}
        />
      ) : null}
      {editing ? null : <CommunityPicker selectedId={communityId} onSelect={setCommunityId} api={communitiesApi} />}
      {lockedSeries ? (
        <ListSection title={eventsText.create.when}>
          <FormField description={eventsText.series.locked}>
            <Text>{eventsText.series.lockedMoment(event.date, event.startTime ?? '', event.endTime ?? '')}</Text>
            {event.place ? <Text>{event.place.name}</Text> : null}
          </FormField>
        </ListSection>
      ) : (
        <ListSection title={eventsText.create.when}>
          <FormField label={dateLabel}>
            <DateField
              label={dateLabel}
              mode="date"
              minimumDate={startOfDay(new Date())}
              value={date}
              hint={problemOf('date') ?? undefined}
              invalid={problemOf('date') !== null}
              onChange={setDate}
            />
            <FieldProblem message={problemOf('date')} />
          </FormField>
          {fields.includes('startTime') ? (
            <FormField label={eventsText.create.startTime}>
              <DateField
                label={eventsText.create.startTime}
                mode="time"
                value={startTime}
                hint={problemOf('startTime') ?? undefined}
                invalid={problemOf('startTime') !== null}
                onChange={setStartTime}
              />
              <FieldProblem message={problemOf('startTime')} />
            </FormField>
          ) : null}
          {fields.includes('endTime') ? (
            <FormField label={eventsText.create.endTime}>
              <DateField
                label={eventsText.create.endTime}
                mode="time"
                value={endTime}
                hint={problemOf('endTime') ?? undefined}
                invalid={problemOf('endTime') !== null}
                onChange={setEndTime}
              />
              <FieldProblem message={problemOf('endTime')} />
            </FormField>
          ) : null}
        </ListSection>
      )}
      {type === 'WORD' && !editing ? (
        <ListSection>
          <SwitchRow label={eventsText.series.repeat} value={repeats} onValueChange={setRepeats} />
          {repeats ? (
            <FormField label={eventsText.series.until} description={eventsText.series.untilHint}>
              <DateField
                label={eventsText.series.until}
                mode="date"
                minimumDate={startOfDay(new Date())}
                value={repeatUntil}
                hint={problemOf('repeatUntil') ?? undefined}
                invalid={problemOf('repeatUntil') !== null}
                onChange={setRepeatUntil}
              />
              <FieldProblem message={problemOf('repeatUntil')} />
            </FormField>
          ) : null}
        </ListSection>
      ) : null}
      {fields.includes('readings') ? (
        <ListSection title={eventsText.create.readings}>
          <FormField description={eventsText.create.readingsWarning}>
            <Input
              accessibilityLabel={eventsText.create.readings}
              accessibilityHint={fieldHint(eventsText.create.readingsWarning, problemOf('readings'))}
              invalid={problemOf('readings') !== null}
              maxLength={READINGS_MAX_LENGTH}
              multiline
              numberOfLines={4}
              textAlignVertical="top"
              className="py-3"
              value={readings}
              onChangeText={setReadings}
            />
            <FieldProblem message={problemOf('readings')} />
          </FormField>
        </ListSection>
      ) : null}
      {fields.includes('body') ? (
        <ListSection title={eventsText.create.body}>
          <FormField description={eventsText.create.bodyWarning}>
            <Input
              accessibilityLabel={eventsText.create.body}
              accessibilityHint={fieldHint(eventsText.create.bodyWarning, problemOf('body'))}
              invalid={problemOf('body') !== null}
              maxLength={BODY_MAX_LENGTH}
              multiline
              numberOfLines={4}
              textAlignVertical="top"
              className="py-3"
              value={body}
              onChangeText={setBody}
            />
            <FieldProblem message={problemOf('body')} />
          </FormField>
        </ListSection>
      ) : null}
      {fields.includes('price') ? (
        <ListSection title={eventsText.create.price}>
          <FormField description={eventsText.create.priceHint}>
            <Input
              accessibilityLabel={eventsText.create.price}
              accessibilityHint={fieldHint(eventsText.create.priceHint, problemOf('price'))}
              invalid={problemOf('price') !== null}
              keyboardType="decimal-pad"
              returnKeyType="done"
              onSubmitEditing={Keyboard.dismiss}
              value={price}
              onChangeText={setPrice}
            />
            <FieldProblem message={problemOf('price')} />
          </FormField>
        </ListSection>
      ) : null}
      <FieldProblem message={problem !== null && BOTTOM_PROBLEM_FIELDS.includes(problem.field) ? problem.message : null} />
      {problem?.existingEventId && onOpenEvent ? (
        <Button
          variant="outline"
          accessibilityLabel={eventsText.monthTaken.open}
          onPress={() => onOpenEvent(problem.existingEventId as string)}
        >
          <Text>{eventsText.monthTaken.open}</Text>
        </Button>
      ) : null}
      {saved ? (
        <Text role="status">{editing ? eventsText.edit.saved : eventsText.create.sent(saved.bookingStatus)}</Text>
      ) : null}
      <Button accessibilityLabel={submitLabel} disabled={submitting} onPress={() => void submit()}>
        <Text>{submitting ? eventsText.create.submitting : submitLabel}</Text>
      </Button>
    </FormScroll>
  );
}
