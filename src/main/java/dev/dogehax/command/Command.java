package dev.dogehax.command;

public interface Command {
    String name();

     void execute(String[] args);
}