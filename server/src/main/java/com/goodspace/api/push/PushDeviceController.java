package com.goodspace.api.push;

import com.goodspace.api.user.User;
import com.goodspace.api.user.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/push-devices")
public class PushDeviceController {
    private final PushDevices devices;
    private final UserRepository users;

    public PushDeviceController(PushDevices devices, UserRepository users) {
        this.devices = devices;
        this.users = users;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void register(Principal principal, @Valid @RequestBody DeviceRequest request) {
        // Apple's production server is tried first. ApnsClient moves phones with development builds to the sandbox.
        PushService service = "ios".equals(request.platform()) ? PushService.APNS : PushService.FIREBASE;
        devices.register(userId(principal), request.token(), service);
    }

    @PostMapping("/remove")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(Principal principal, @Valid @RequestBody DeviceRequest request) {
        devices.remove(userId(principal), request.token());
    }

    private long userId(Principal principal) {
        return users.findByEmail(principal.getName()).map(User::getId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account not found."));
    }

    /** Android apps from before iPhone notifications send no platform. */
    public record DeviceRequest(
            @NotBlank @Size(max = 512) String token,
            @Pattern(regexp = "android|ios") String platform) {
    }
}
