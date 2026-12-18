package com.pict.gatesecurity.dto.visitor;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VisitorTokenDecisionRequest {

    @Size(max = 100, message = "Room number must be at most 100 characters")
    private String roomNumber;

    @Size(max = 500, message = "Notes must be at most 500 characters")
    private String notes;

    @Size(max = 500, message = "Reason must be at most 500 characters")
    private String reason;
}
