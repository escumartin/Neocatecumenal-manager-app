package io.github.escumartin.neocatecumenal.agenda.infrastructure.config;

import io.github.escumartin.neocatecumenal.agenda.AgendaApi;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.AnonymizeCreator;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.CreateEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.CreateWordSeries;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.DeleteEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.EditSeriesTexts;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.GetEvent;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.ListUpcomingEvents;
import io.github.escumartin.neocatecumenal.agenda.application.port.in.PurgeExpiredEvents;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.CommunityDirectory;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.ConvivenceCalendarLock;
import io.github.escumartin.neocatecumenal.agenda.application.port.out.EventRepository;
import io.github.escumartin.neocatecumenal.agenda.application.service.AgendaApiAdapter;
import io.github.escumartin.neocatecumenal.agenda.application.service.AnonymizeCreatorService;
import io.github.escumartin.neocatecumenal.agenda.application.service.CreateEventService;
import io.github.escumartin.neocatecumenal.agenda.application.service.CreateWordSeriesService;
import io.github.escumartin.neocatecumenal.agenda.application.service.DeleteEventService;
import io.github.escumartin.neocatecumenal.agenda.application.service.EditEventService;
import io.github.escumartin.neocatecumenal.agenda.application.service.EditSeriesTextsService;
import io.github.escumartin.neocatecumenal.agenda.application.service.GetEventService;
import io.github.escumartin.neocatecumenal.agenda.application.service.ListUpcomingEventsService;
import io.github.escumartin.neocatecumenal.agenda.application.service.PurgeExpiredEventsService;
import io.github.escumartin.neocatecumenal.spaces.SpacesApi;
import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AgendaConfig {

    @Bean
    AgendaApi agendaApi(EventRepository events) {
        return new AgendaApiAdapter(events);
    }

    @Bean
    AgendaServiceClock agendaServiceClock(Clock clock) {
        return new AgendaServiceClock(clock.withZone(ZoneId.of("Europe/Madrid")));
    }

    @Bean
    CreateEvent createEvent(SpacesApi spaces, EventRepository events, CommunityDirectory communities,
            ConvivenceCalendarLock calendarLock, AgendaServiceClock clock) {
        return new CreateEventService(spaces, events, communities, calendarLock, clock.clock());
    }

    @Bean
    GetEvent getEvent(SpacesApi spaces, EventRepository events) {
        return new GetEventService(spaces, events);
    }

    @Bean
    ListUpcomingEvents listUpcomingEvents(SpacesApi spaces, EventRepository events, AgendaServiceClock clock) {
        return new ListUpcomingEventsService(spaces, events, clock.clock());
    }

    @Bean
    EditEvent editEvent(SpacesApi spaces, EventRepository events, CommunityDirectory communities,
            ConvivenceCalendarLock calendarLock, AgendaServiceClock clock) {
        return new EditEventService(spaces, events, communities, calendarLock, clock.clock());
    }

    @Bean
    DeleteEvent deleteEvent(SpacesApi spaces, EventRepository events, AgendaServiceClock clock) {
        return new DeleteEventService(spaces, events, clock.clock());
    }

    @Bean
    CreateWordSeries createWordSeries(SpacesApi spaces, EventRepository events, CommunityDirectory communities,
            AgendaServiceClock clock) {
        return new CreateWordSeriesService(spaces, events, communities, clock.clock());
    }

    @Bean
    EditSeriesTexts editSeriesTexts(SpacesApi spaces, EventRepository events, CommunityDirectory communities,
            AgendaServiceClock clock) {
        return new EditSeriesTextsService(spaces, events, communities, clock.clock());
    }

    @Bean
    AnonymizeCreator anonymizeCreator(EventRepository events) {
        return new AnonymizeCreatorService(events);
    }

    @Bean
    PurgeExpiredEvents purgeExpiredEvents(EventRepository events, AgendaServiceClock clock) {
        return new PurgeExpiredEventsService(events, clock.clock());
    }
}
