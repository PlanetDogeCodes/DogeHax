package dev.dogehax;

import dev.dogehax.feature.FeatureManager;
import dev.dogehax.command.CommandManager;

public class DogeHax {
    public static DogeHax INSTANCE;
    public static FeatureManager featureManager;
    public static CommandManager commandManager;

    public static String Name = "DogeHax";
    public static String Version = "v3";

    public void init() {
        INSTANCE = this;

        featureManager = new FeatureManager();
        featureManager.init();

        commandManager = new CommandManager();
        commandManager.init();
    }
}