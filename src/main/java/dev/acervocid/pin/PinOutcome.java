package dev.acervocid.pin;

import dev.acervocid.media.PinStatus;

public record PinOutcome(String kuboCid, PinStatus status, String detail) {
}
