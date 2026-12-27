package dev.gamepulse;

import dev.gamepulse.controller.HealthController;
import dev.gamepulse.controller.RequestErrorHandler;
import dev.gamepulse.repository.DeliveryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class HealthControllerTest {
    @Test
    void unavailableDatabaseReturns503WithoutConnectionDetails() throws Exception {
        var deliveries = mock(DeliveryRepository.class);
        when(deliveries.summary(any())).thenThrow(new CannotGetJdbcConnectionException("private-detail"));
        var mvc = MockMvcBuilders.standaloneSetup(new HealthController(deliveries, Clock.systemUTC(), false))
                .setControllerAdvice(new RequestErrorHandler()).build();
        mvc.perform(get("/api/health")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(content().string(not(containsString("private-detail"))));
    }
}
