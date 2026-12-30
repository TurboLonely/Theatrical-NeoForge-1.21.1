package dev.imabad.theatrical.commands;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import dev.imabad.theatrical.networks.*;
import dev.imabad.theatrical.networks.members.TheatricalNetworkMember;
import dev.imabad.theatrical.networks.members.TheatricalNetworkMemberRole;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.server.players.PlayerList;

import java.util.*;
import java.util.stream.Collectors;

public class NetworkCommand {

    private static final SimpleCommandExceptionType ERROR_NETWORK_DOES_NOT_EXIST = new SimpleCommandExceptionType(
            Component.translatable("commands.network.notfound")
    );

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("theatrical")
                .then(Commands.literal("networks")
                        .executes(NetworkCommand::listNetworks)
                )
                .then(Commands.literal("network")
                        .then(Commands.literal("new")
                                .then(Commands.argument("mode", DMXNetworkModeArgument.networkMode())
                                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                                .executes(NetworkCommand::createNetwork))))
                        .then(Commands.argument("id", StringArgumentType.string())
                                .suggests((commandContext, suggestionsBuilder) -> SharedSuggestionProvider.suggest(
                                        getNetworksForPlayer(commandContext)
                                                .stream()
                                                .map(serverPlayer -> serverPlayer.id().toString()),
                                        suggestionsBuilder
                                ))
                                .executes(NetworkCommand::getNetwork)
                                .then(Commands.literal("members")
                                        .executes(NetworkCommand::listNetworkMembers)
                                ).then(Commands.literal("rename")
                                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                                .executes(NetworkCommand::renameNetwork)
                                        )
                                ).then(Commands.literal("delete")
                                        .executes(NetworkCommand::deleteNetwork)
                                ).then(Commands.literal("mode")
                                        .then(Commands.argument("mode", DMXNetworkModeArgument.networkMode())
                                                .executes(NetworkCommand::changeNetworkMode))
                                ).then(Commands.literal("setrole")
                                        .then(Commands.argument("target", GameProfileArgument.gameProfile())
                                                .suggests(
                                                        (commandContext, suggestionsBuilder) -> {
                                                            TheatricalNetwork network = getDMXNetwork(commandContext);
                                                            if (!canAdminNetwork(commandContext, network)) {
                                                                return suggestionsBuilder.buildFuture();
                                                            }
                                                            GameProfileCache profileCache = commandContext.getSource()
                                                                    .getServer().getProfileCache();
                                                            return SharedSuggestionProvider.suggest(
                                                                    network.members().members().stream()
                                                                            .map(member -> resolvePlayerName(profileCache, member.playerId())),
                                                                    suggestionsBuilder
                                                            );
                                                        }
                                                ).then(Commands.argument("role", MemberRoleArgument.memberRole())
                                                        .executes(NetworkCommand::changeMemberRole)))
                                )
                                .then(Commands.literal("add")
                                        .then(Commands.argument("targets", GameProfileArgument.gameProfile())
                                                .suggests(
                                                        (commandContext, suggestionsBuilder) -> {
                                                            PlayerList playerList = commandContext.getSource().getServer().getPlayerList();
                                                            return SharedSuggestionProvider.suggest(
                                                                    playerList.getPlayers()
                                                                            .stream()
                                                                            .map(serverPlayer -> serverPlayer.getGameProfile().getName()),
                                                                    suggestionsBuilder
                                                            );
                                                        }
                                                )
                                                .executes(NetworkCommand::addPlayer)))
                                .then(Commands.literal("remove")
                                        .then(Commands.argument("targets", GameProfileArgument.gameProfile())
                                                .suggests(
                                                        (commandContext, suggestionsBuilder) -> {
                                                            TheatricalNetwork network = getDMXNetwork(commandContext);
                                                            if (!canAdminNetwork(commandContext, network)) {
                                                                return suggestionsBuilder.buildFuture();
                                                            }
                                                            GameProfileCache profileCache = commandContext.getSource()
                                                                    .getServer().getProfileCache();
                                                            return SharedSuggestionProvider.suggest(
                                                                    network.members().members().stream()
                                                                            .map(member -> resolvePlayerName(profileCache, member.playerId())),
                                                                    suggestionsBuilder
                                                            );
                                                        }
                                                )
                                                .executes(NetworkCommand::removePlayer)))
                        )
                )
        );
    }

    private static int changeMemberRole(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        TheatricalNetwork theatricalNetwork = getDMXNetwork(context);
        requireAdmin(context, theatricalNetwork);
        Collection<GameProfile> players = GameProfileArgument.getGameProfiles(context, "target");
        TheatricalNetworkMemberRole role = MemberRoleArgument.getMode(context, "role");
        for (GameProfile player : players) {
            theatricalNetwork.members().setMemberRole(player.getId(), role);
        }
        context.getSource().sendSuccess(() -> Component.translatable("commands.network.updated"), false);
        return 1;
    }

    private static int changeNetworkMode(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        TheatricalNetwork theatricalNetwork = getDMXNetwork(context);
        requireAdmin(context, theatricalNetwork);
        TheatricalNetworkMode mode = DMXNetworkModeArgument.getMode(context, "mode");
        TheatricalNetworkMode oldMode = theatricalNetwork.mode();
        theatricalNetwork.setMode(mode);
        TheatricalNetworkData data = TheatricalNetworkData.getInstance(context.getSource().getServer().overworld());
        List<UUID> members = new ArrayList<>();
        for (TheatricalNetworkMember member : theatricalNetwork.members().members()) {
            ServerPlayer player = context.getSource().getServer().getPlayerList().getPlayer(member.playerId());
            if (player != null) {
                data.notifyNetworks(player);
                members.add(player.getUUID());
            }
        }
        if (theatricalNetwork.mode() == TheatricalNetworkMode.PUBLIC || oldMode == TheatricalNetworkMode.PUBLIC) {
            for (ServerPlayer player : context.getSource().getServer().getPlayerList().getPlayers()) {
                if (!members.contains(player.getUUID())) {
                    data.notifyNetworks(player);
                }
            }
        }
        context.getSource().sendSuccess(() -> Component.translatable("commands.network.updated"), false);
        return 1;
    }

    private static int createNetwork(CommandContext<CommandSourceStack> context) {
        String newName = StringArgumentType.getString(context, "name");
        TheatricalNetworkMode mode = DMXNetworkModeArgument.getMode(context, "mode");
        TheatricalNetworkData data = TheatricalNetworkData.getInstance(context.getSource().getServer().overworld());
        TheatricalNetwork network = data.createNetwork(newName, mode);
        if (context.getSource().isPlayer()) {
            ServerPlayer creator = context.getSource().getPlayer();
            if (creator != null) {
                network.members().addMember(creator.getUUID(), TheatricalNetworkMemberRole.ADMIN);
                if (network.mode() != TheatricalNetworkMode.PUBLIC) {
                    data.notifyNetworks(creator);
                }
            }
        }
        if (network.mode() == TheatricalNetworkMode.PUBLIC) {
            for (ServerPlayer player : context.getSource().getServer().getPlayerList().getPlayers()) {
                data.notifyNetworks(player);
            }
        }
        context.getSource().sendSuccess(() -> Component.translatable("commands.network.created"), false);

        return 1;
    }

    private static int listNetworkMembers(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        TheatricalNetwork theatricalNetwork = getDMXNetwork(context);
        requireMemberOrPublic(context, theatricalNetwork);
        GameProfileCache profileCache = context.getSource().getServer().getProfileCache();
        List<String> list = theatricalNetwork.members().members()
                .stream().map(TheatricalNetworkMember::playerId)
                .map(playerUUID -> resolvePlayerName(profileCache, playerUUID))
                .toList();
        context.getSource().sendSuccess(() -> Component.translatable("commands.network.members", list.size(), String.join(", ", list)), false);
        return 1;
    }

    private static int getNetwork(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        TheatricalNetwork theatricalNetwork = getDMXNetwork(context);
        requireMemberOrPublic(context, theatricalNetwork);
        context.getSource().sendSuccess(() -> Component.translatable("commands.network", Component.literal(theatricalNetwork.name()), theatricalNetwork.id().toString(), theatricalNetwork.members().members().size()), false);
        return 1;
    }

    private static int addPlayer(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        TheatricalNetwork theatricalNetwork = getDMXNetwork(context);
        requireAdmin(context, theatricalNetwork);
        int i = 0;
        TheatricalNetworkData data = TheatricalNetworkData.getInstance(context.getSource().getServer().overworld());
        Collection<GameProfile> players = GameProfileArgument.getGameProfiles(context, "targets");
        for (GameProfile player : players) {
            if (!theatricalNetwork.members().isMember(player.getId())) {
                theatricalNetwork.members().addMember(player.getId(), TheatricalNetworkMemberRole.NONE);
                context.getSource().sendSuccess(() -> Component.translatable("commands.network.members.add.success", Component.literal(player.getName())), false);
                ServerPlayer serverPlayer = context.getSource().getServer().getPlayerList().getPlayer(player.getId());
                if (serverPlayer != null) {
                    data.notifyNetworks(serverPlayer);
                }
                i++;
            } else {
                context.getSource().sendFailure(Component.translatable("commands.network.members.add.failed"));
            }
        }
        return i;
    }

    private static int renameNetwork(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        TheatricalNetwork theatricalNetwork = getDMXNetwork(context);
        requireAdmin(context, theatricalNetwork);
        String newName = StringArgumentType.getString(context, "name");
        theatricalNetwork.setName(newName);
        TheatricalNetworkData data = TheatricalNetworkData.getInstance(context.getSource().getServer().overworld());
        List<UUID> members = new ArrayList<>();
        for (TheatricalNetworkMember member : theatricalNetwork.members().members()) {
            ServerPlayer player = context.getSource().getServer().getPlayerList().getPlayer(member.playerId());
            if (player != null) {
                data.notifyNetworks(player);
                members.add(player.getUUID());
            }
        }
        if (theatricalNetwork.mode() == TheatricalNetworkMode.PUBLIC) {
            for (ServerPlayer player : context.getSource().getServer().getPlayerList().getPlayers()) {
                if (!members.contains(player.getUUID())) {
                    data.notifyNetworks(player);
                }
            }
        }
        return 1;
    }

    private static int deleteNetwork(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        TheatricalNetwork theatricalNetwork = getDMXNetwork(context);
        requireAdmin(context, theatricalNetwork);

        TheatricalNetworkData data = TheatricalNetworkData.getInstance(context.getSource().getServer().overworld());
        data.deleteNetwork(theatricalNetwork);
        List<UUID> members = new ArrayList<>();
        for (TheatricalNetworkMember member : theatricalNetwork.members().members()) {
            ServerPlayer player = context.getSource().getServer().getPlayerList().getPlayer(member.playerId());
            if (player != null) {
                data.notifyNetworks(player);
                members.add(player.getUUID());
            }
        }
        if (theatricalNetwork.mode() == TheatricalNetworkMode.PUBLIC) {
            for (ServerPlayer player : context.getSource().getServer().getPlayerList().getPlayers()) {
                if (!members.contains(player.getUUID())) {
                    data.notifyNetworks(player);
                }
            }
        }
        context.getSource().sendSuccess(() -> Component.translatable("commands.network.deleted"), false);
        return 1;
    }

    private static int removePlayer(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        TheatricalNetwork theatricalNetwork = getDMXNetwork(context);
        requireAdmin(context, theatricalNetwork);
        int removed = 0;
        TheatricalNetworkData data = TheatricalNetworkData.getInstance(context.getSource().getServer().overworld());
        Collection<GameProfile> players = GameProfileArgument.getGameProfiles(context, "targets");
        for (GameProfile player : players) {
            if (theatricalNetwork.members().isMember(player.getId())) {
                theatricalNetwork.members().removeMember(player.getId());
                ServerPlayer serverPlayer = context.getSource().getServer().getPlayerList().getPlayer(player.getId());
                if (serverPlayer != null) {
                    theatricalNetwork.dmx().removeSender(serverPlayer);
                    data.notifyNetworks(serverPlayer);
                }
                context.getSource().sendSuccess(() -> Component.translatable("commands.network.members.remove.success", Component.literal(player.getName())), false);
                removed++;
            }
        }
        return removed;
    }

    private static Collection<TheatricalNetwork> getNetworksForPlayer(CommandContext<CommandSourceStack> context) {
        TheatricalNetworkData instance = TheatricalNetworkData.
                getInstance(context.getSource().getServer().overworld());
        if (isSourceOperator(context)) {
            return instance.getAllNetworks();
        }
        ServerPlayer player = context.getSource().getPlayer();
        return player != null ? instance.getNetworksForPlayer(player.getUUID()) : Collections.emptyList();
    }

    private static int listNetworks(CommandContext<CommandSourceStack> context) {
        TheatricalNetworkData instance = TheatricalNetworkData.
                getInstance(context.getSource().getServer().overworld());
        List<String> networks;
        if (isSourceOperator(context)) {
            networks = instance.getAllNetworks().stream()
                    .map(TheatricalNetwork::name).collect(Collectors.toList());
        } else {
            ServerPlayer player = context.getSource().getPlayer();
            networks = player != null
                    ? instance.getNetworksForPlayer(player.getUUID()).stream().map(TheatricalNetwork::name).collect(Collectors.toList())
                    : Collections.emptyList();
        }
        context.getSource().sendSuccess(() -> Component.translatable("commands.networks",
                networks.size(), String.join(", ", networks)), false);
        return 1;
    }

    private static boolean isSourceOperator(CommandContext<CommandSourceStack> context) {
        return context.getSource().hasPermission(context.getSource().getServer().getOperatorUserPermissionLevel());
    }

    private static boolean canAdminNetwork(CommandContext<CommandSourceStack> context, TheatricalNetwork network) {
        if (isSourceOperator(context)) {
            return true;
        }
        ServerPlayer player = context.getSource().getPlayer();
        return player != null && network.members().isAdmin(player.getUUID());
    }

    private static void requireAdmin(CommandContext<CommandSourceStack> context, TheatricalNetwork network) throws CommandSyntaxException {
        if (!canAdminNetwork(context, network)) {
            throw ERROR_NETWORK_DOES_NOT_EXIST.create();
        }
    }

    private static void requireMemberOrPublic(CommandContext<CommandSourceStack> context, TheatricalNetwork network) throws CommandSyntaxException {
        if (isSourceOperator(context)) {
            return;
        }
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null || (!network.members().isMember(player.getUUID()) && network.mode() != TheatricalNetworkMode.PUBLIC)) {
            throw ERROR_NETWORK_DOES_NOT_EXIST.create();
        }
    }

    private static String resolvePlayerName(GameProfileCache profileCache, UUID playerId) {
        if (profileCache != null) {
            Optional<GameProfile> profile = profileCache.get(playerId);
            if (profile.isPresent() && profile.get().getName() != null) {
                return profile.get().getName();
            }
        }
        return playerId.toString();
    }

    private static TheatricalNetwork getDMXNetwork(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        TheatricalNetworkData instance = TheatricalNetworkData.
                getInstance(context.getSource().getServer().overworld());
        try {
            String id = context.getArgument("id", String.class);
            UUID uuid = UUID.fromString(id);
            TheatricalNetwork network = instance.getNetwork(uuid);
            if (network != null) {
                return network;
            }
        } catch (Exception ignored) {
        }
        throw ERROR_NETWORK_DOES_NOT_EXIST.create();
    }
}
