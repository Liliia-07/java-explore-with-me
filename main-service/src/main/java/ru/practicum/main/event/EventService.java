package ru.practicum.main.event;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.main.category.CategoryRepository;
import ru.practicum.main.category.dto.CategoryDto;
import ru.practicum.main.event.dto.*;
import ru.practicum.main.exception.BadRequestException;
import ru.practicum.main.exception.ConflictException;
import ru.practicum.main.exception.NotFoundException;
import ru.practicum.main.model.Category;
import ru.practicum.main.model.Event;
import ru.practicum.main.model.User;
import ru.practicum.main.model.EventState;
import ru.practicum.main.model.RequestStatus;
import ru.practicum.main.request.ParticipationRequestRepository;
import ru.practicum.main.user.UserRepository;
import ru.practicum.main.user.dto.UserDto;
import ru.practicum.stats.client.StatsClient;
import ru.practicum.stats.dto.EndpointHitDto;
import ru.practicum.stats.dto.ViewStatsDto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class EventService {

    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final ParticipationRequestRepository requestRepository;
    private final StatsClient statsClient;

    @Transactional
    public EventFullDto addEvent(Long userId, NewEventDto request) {
        User initiator = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User with id=" + userId + " was not found"));
        Category category = categoryRepository.findById(request.getCategory())
                .orElseThrow(() -> new NotFoundException("Category with id=" + request.getCategory() + " was not found"));

        if (request.getEventDate().isBefore(LocalDateTime.now().plusHours(2))) {
            throw new BadRequestException("Field: eventDate. Error: должно содержать дату, которая еще не наступила. Value: " + request.getEventDate());
        }

        Event event = Event.builder()
                .annotation(request.getAnnotation())
                .category(category)
                .description(request.getDescription())
                .eventDate(request.getEventDate())
                .initiator(initiator)
                .location(request.getLocation())
                .paid(request.getPaid())
                .participantLimit(request.getParticipantLimit())
                .requestModeration(request.getRequestModeration())
                .title(request.getTitle())
                .state(EventState.PENDING)
                .createdOn(LocalDateTime.now())
                .build();

        Event savedEvent = eventRepository.save(event);
        return mapToFullDto(savedEvent, 0L);
    }

    @Transactional(readOnly = true)
    public List<EventShortDto> getUserEvents(Long userId, int from, int size) {
        if (!userRepository.existsById(userId)) {
            throw new NotFoundException("User with id=" + userId + " was not found");
        }
        Pageable pageable = PageRequest.of(from / size, size);
        return eventRepository.findAllByInitiatorId(userId, pageable).stream()
                .map(e -> mapToShortDto(e, 0L))
                .collect(Collectors.toList());
    }

    @Transactional
    public EventFullDto updateEventByUser(Long userId, Long eventId, UpdateEventUserRequest request) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException("Event with id=" + eventId + " was not found"));

        if (!event.getInitiator().getId().equals(userId)) {
            throw new NotFoundException("Event with id=" + eventId + " was not found for user " + userId);
        }

        if (event.getState() == EventState.PUBLISHED) {
            throw new ConflictException("Only pending or canceled events can be changed");
        }

        if (request.getEventDate() != null && request.getEventDate().isBefore(LocalDateTime.now().plusHours(2))) {
            throw new BadRequestException("Field: eventDate. Error: должно содержать дату, которая еще не наступила.");
        }

        if (request.getAnnotation() != null) event.setAnnotation(request.getAnnotation());
        if (request.getDescription() != null) event.setDescription(request.getDescription());
        if (request.getEventDate() != null) event.setEventDate(request.getEventDate());
        if (request.getPaid() != null) event.setPaid(request.getPaid());
        if (request.getParticipantLimit() != null) event.setParticipantLimit(request.getParticipantLimit());
        if (request.getRequestModeration() != null) event.setRequestModeration(request.getRequestModeration());
        if (request.getTitle() != null) event.setTitle(request.getTitle());

        if (request.getCategory() != null) {
            Category category = categoryRepository.findById(request.getCategory())
                    .orElseThrow(() -> new NotFoundException("Category with id=" + request.getCategory() + " was not found"));
            event.setCategory(category);
        }

        if (request.getLocation() != null) {
            event.setLocation(request.getLocation());
        }

        if (request.getStateAction() != null) {
            if (request.getStateAction().equals("SEND_TO_REVIEW")) {
                event.setState(EventState.PENDING);
            } else if (request.getStateAction().equals("CANCEL_REVIEW")) {
                event.setState(EventState.CANCELED);
            }
        }

        return mapToFullDto(eventRepository.save(event), 0L);
    }

    @Transactional
    public EventFullDto updateEventByAdmin(Long eventId, UpdateEventAdminRequest request) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException("Event with id=" + eventId + " was not found"));

        if (request.getEventDate() != null && request.getEventDate().isBefore(LocalDateTime.now().plusHours(1))) {
            throw new BadRequestException("Field: eventDate. Error: должно содержать дату, которая еще не наступила.");
        }

        if (request.getAnnotation() != null) event.setAnnotation(request.getAnnotation());
        if (request.getDescription() != null) event.setDescription(request.getDescription());
        if (request.getEventDate() != null) event.setEventDate(request.getEventDate());
        if (request.getPaid() != null) event.setPaid(request.getPaid());
        if (request.getParticipantLimit() != null) event.setParticipantLimit(request.getParticipantLimit());
        if (request.getRequestModeration() != null) event.setRequestModeration(request.getRequestModeration());
        if (request.getTitle() != null) event.setTitle(request.getTitle());

        if (request.getCategory() != null) {
            Category category = categoryRepository.findById(request.getCategory())
                    .orElseThrow(() -> new NotFoundException("Category with id=" + request.getCategory() + " was not found"));
            event.setCategory(category);
        }

        if (request.getLocation() != null) {
            event.setLocation(request.getLocation());
        }

        if (request.getStateAction() != null) {
            if (request.getStateAction().equals("PUBLISH_EVENT")) {
                if (event.getState() != EventState.PENDING) {
                    throw new ConflictException("Cannot publish the event because it's not in the right state: " + event.getState());
                }
                event.setState(EventState.PUBLISHED);
                event.setPublishedOn(LocalDateTime.now());
            } else if (request.getStateAction().equals("REJECT_EVENT")) {
                if (event.getState() == EventState.PUBLISHED) {
                    throw new ConflictException("Cannot reject the event because it's already published");
                }
                event.setState(EventState.CANCELED);
            }
        }

        return mapToFullDto(eventRepository.save(event), 0L);
    }

    @Transactional(readOnly = true)
    public List<EventFullDto> getEventsForAdmin(List<Long> users, List<String> states, List<Long> categories,
                                                LocalDateTime rangeStart, LocalDateTime rangeEnd,
                                                int from, int size) {
        Pageable pageable = PageRequest.of(from / size, size);

        List<EventState> eventStates = null;
        if (states != null && !states.isEmpty()) {
            eventStates = states.stream().map(EventState::valueOf).collect(Collectors.toList());
        }

        if (rangeStart == null) rangeStart = LocalDateTime.of(1970, 1, 1, 0, 0);
        if (rangeEnd == null) rangeEnd = LocalDateTime.of(2100, 1, 1, 0, 0);

        Page<Event> events = eventRepository.findEventsForAdmin(users, eventStates, categories, rangeStart, rangeEnd, pageable);
        return events.stream().map(e -> mapToFullDto(e, 0L)).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<EventShortDto> getPublicEvents(String text, List<Long> categories, Boolean paid,
                                               LocalDateTime rangeStart, LocalDateTime rangeEnd,
                                               Boolean onlyAvailable, String sort, int from, int size,
                                               String ip) {
        if (rangeStart != null && rangeEnd != null && rangeStart.isAfter(rangeEnd)) {
            throw new BadRequestException("Start date must be before end date");
        }

        Pageable pageable = PageRequest.of(from / size, size);

        if (rangeStart == null) rangeStart = LocalDateTime.now();
        if (rangeEnd == null) rangeEnd = LocalDateTime.of(2100, 1, 1, 0, 0);

        Page<Event> eventsPage = eventRepository.findPublicEvents(text, categories, paid, rangeStart, rangeEnd, onlyAvailable, pageable);
        List<Event> events = eventsPage.getContent();

        List<String> uris = events.stream().map(e -> "/events/" + e.getId()).collect(Collectors.toList());
        Map<String, Long> viewsMap = getViewsForEvents(uris,
                LocalDateTime.of(1970, 1, 1, 0, 0),
                LocalDateTime.now().plusMinutes(1));

        List<EventShortDto> result = events.stream()
                .map(e -> mapToShortDto(e, viewsMap.getOrDefault("/events/" + e.getId(), 0L)))
                .collect(Collectors.toList());

        if ("VIEWS".equals(sort)) {
            result.sort((a, b) -> Long.compare(b.getViews(), a.getViews()));
        } else if ("EVENT_DATE".equals(sort)) {
            result.sort((a, b) -> a.getEventDate().compareTo(b.getEventDate()));
        }

        statsClient.saveHit(EndpointHitDto.builder()
                .app("ewm-main-service")
                .uri("/events")
                .ip(ip)
                .timestamp(LocalDateTime.now())
                .build());

        return result;
    }

    @Transactional
    public EventFullDto getPublicEvent(Long eventId, String ip) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException("Event with id=" + eventId + " was not found"));

        if (event.getState() != EventState.PUBLISHED) {
            throw new NotFoundException("Event with id=" + eventId + " was not found");
        }

        statsClient.saveHit(EndpointHitDto.builder()
                .app("ewm-main-service")
                .uri("/events/" + eventId)
                .ip(ip)
                .timestamp(LocalDateTime.now())
                .build());

        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        Map<String, Long> viewsMap = getViewsForEvents(List.of("/events/" + eventId),
                LocalDateTime.of(1970, 1, 1, 0, 0),
                LocalDateTime.now().plusMinutes(1));

        return mapToFullDto(event, viewsMap.getOrDefault("/events/" + eventId, 0L));
    }

    @Transactional(readOnly = true)
    public EventFullDto getUserEvent(Long userId, Long eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException("Event with id=" + eventId + " was not found"));
        if (!event.getInitiator().getId().equals(userId)) {
            throw new NotFoundException("Event with id=" + eventId + " was not found for user " + userId);
        }
        return mapToFullDto(event, 0L);
    }

    private Map<String, Long> getViewsForEvents(List<String> uris, LocalDateTime start, LocalDateTime end) {
        try {
            List<ViewStatsDto> stats = statsClient.getStats(start, end, uris, true);
            return stats.stream().collect(Collectors.toMap(ViewStatsDto::getUri, ViewStatsDto::getHits));
        } catch (Exception e) {
            return Map.of();
        }
    }

    private Long getConfirmedRequests(Long eventId) {
        return requestRepository.countByEventIdAndStatus(eventId, RequestStatus.CONFIRMED);
    }

    private EventFullDto mapToFullDto(Event event, Long views) {
        return EventFullDto.builder()
                .id(event.getId())
                .annotation(event.getAnnotation())
                .category(CategoryDto.builder().id(event.getCategory().getId()).name(event.getCategory().getName()).build())
                .createdOn(event.getCreatedOn())
                .description(event.getDescription())
                .eventDate(event.getEventDate())
                .initiator(UserDto.builder().id(event.getInitiator().getId()).name(event.getInitiator().getName()).email(event.getInitiator().getEmail()).build())
                .location(event.getLocation())
                .paid(event.getPaid())
                .participantLimit(event.getParticipantLimit())
                .publishedOn(event.getPublishedOn())
                .requestModeration(event.getRequestModeration())
                .state(event.getState().name())
                .title(event.getTitle())
                .confirmedRequests(getConfirmedRequests(event.getId()))
                .views(views)
                .build();
    }

    private EventShortDto mapToShortDto(Event event, Long views) {
        return EventShortDto.builder()
                .id(event.getId())
                .annotation(event.getAnnotation())
                .category(CategoryDto.builder().id(event.getCategory().getId()).name(event.getCategory().getName()).build())
                .eventDate(event.getEventDate())
                .initiator(UserDto.builder().id(event.getInitiator().getId()).name(event.getInitiator().getName()).email(event.getInitiator().getEmail()).build())
                .paid(event.getPaid())
                .title(event.getTitle())
                .confirmedRequests(getConfirmedRequests(event.getId()))
                .views(views)
                .build();
    }
}