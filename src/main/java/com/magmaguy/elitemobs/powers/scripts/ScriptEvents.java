package com.magmaguy.elitemobs.powers.scripts;

import com.magmaguy.elitemobs.powers.scripts.caching.ScriptEventsBlueprint;
import lombok.Getter;


public class ScriptEvents {
    @Getter
    private final ScriptEventsBlueprint scriptEventsBlueprint;

    public ScriptEvents(ScriptEventsBlueprint eventsBlueprint) {
        this.scriptEventsBlueprint = eventsBlueprint;
    }

    public boolean isTargetEvent(Class clazz) {
        return scriptEventsBlueprint.getEvents().contains(clazz);
    }
}
