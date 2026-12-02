package ru.practicum.main.event.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import ru.practicum.main.model.Location;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NewEventDto {

    @NotBlank(message = "must not be blank")
    @Size(min = 20, max = 2000, message = "must be between 20 and 2000 characters")
    private String annotation;

    @NotNull(message = "must not be null")
    private Long category;

    @NotBlank(message = "must not be blank")
    @Size(min = 20, max = 7000, message = "must be between 20 and 7000 characters")
    private String description;

    @NotNull(message = "must not be null")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime eventDate;

    @NotNull(message = "must not be null")
    private Location location;

    @Builder.Default
    private Boolean paid = false;

    @PositiveOrZero(message = "must be positive or zero")
    @Builder.Default
    private Integer participantLimit = 0;

    @Builder.Default
    private Boolean requestModeration = true;

    @NotBlank(message = "must not be blank")
    @Size(min = 3, max = 120, message = "must be between 3 and 120 characters")
    private String title;
}