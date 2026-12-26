package net.minecraft.client;
public final class Minecraft {public Object player,level;public Server server;public Server getCurrentServer(){return server;}public static final class Server {public String ip;public Server(String ip){this.ip=ip;}}}

