package dev.dogehax.event;

import dev.dogehax.DogeHax;

public class Event {
    public boolean cancelled = false;

    public boolean isCancelled() {
        return cancelled;
    }

    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }
    
    public void call() {
        DogeHax.featureManager.onEvent(this);
    }
}