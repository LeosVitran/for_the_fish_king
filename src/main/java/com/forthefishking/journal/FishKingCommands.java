package com.forthefishking.journal;

import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.registry.ModAttachments;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Multiplayer leaderboard & personal stats commands:
 * <ul>
 *   <li>{@code /fishking stats} — personal journal overview</li>
 *   <li>{@code /fishking leaderboard [length|weight]} — server-wide Longest / Heaviest Fish King rankings</li>
 * </ul>
 */
public final class FishKingCommands {

    private record LeaderboardRow(
            String playerName,
            ResourceLocation speciesId,
            FishingJournalData.SpeciesRecord record
    ) {}

    private FishKingCommands() {}

    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("fishking")
                .then(Commands.literal("stats")
                        .executes(ctx -> showPersonalStats(ctx.getSource())))
                .then(Commands.literal("leaderboard")
                        .executes(ctx -> showLeaderboard(ctx.getSource(), "length"))
                        .then(Commands.argument("metric", StringArgumentType.word())
                                .executes(ctx -> showLeaderboard(ctx.getSource(), StringArgumentType.getString(ctx, "metric")))))
                .then(Commands.literal("top")
                        .executes(ctx -> showLeaderboard(ctx.getSource(), "length"))
                        .then(Commands.argument("metric", StringArgumentType.word())
                                .executes(ctx -> showLeaderboard(ctx.getSource(), StringArgumentType.getString(ctx, "metric")))))
        );
    }

    private static int showPersonalStats(CommandSourceStack source) {
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            return 0;
        }
        FishingJournalData journal = player.getData(ModAttachments.FISHING_JOURNAL.get());
        source.sendSuccess(() -> Component.translatable(
                "command.forthefishking.stats_header",
                journal.discoveredSpeciesCount(),
                journal.totalCatchCount(),
                journal.totalFishKingCount()
        ).withStyle(ChatFormatting.GOLD), false);

        journal.longestOverall().ifPresent(entry -> source.sendSuccess(() -> Component.translatable(
                "command.forthefishking.stats_longest",
                FishSpecimenItem.resolveFishDisplayName(entry.getKey()),
                entry.getValue().formattedBestLength()
        ).withStyle(ChatFormatting.AQUA), false));

        journal.heaviestOverall().ifPresent(entry -> source.sendSuccess(() -> Component.translatable(
                "command.forthefishking.stats_heaviest",
                FishSpecimenItem.resolveFishDisplayName(entry.getKey()),
                entry.getValue().formattedBestWeight()
        ).withStyle(ChatFormatting.GREEN), false));
        return 1;
    }

    private static int showLeaderboard(CommandSourceStack source, String metric) {
        boolean byWeight = "weight".equalsIgnoreCase(metric) || "w".equalsIgnoreCase(metric);
        List<LeaderboardRow> rows = new ArrayList<>();

        for (ServerPlayer player : source.getServer().getPlayerList().getPlayers()) {
            FishingJournalData journal = player.getData(ModAttachments.FISHING_JOURNAL.get());
            Optional<Map.Entry<ResourceLocation, FishingJournalData.SpeciesRecord>> best =
                    byWeight ? journal.heaviestOverall() : journal.longestOverall();
            best.ifPresent(entry -> rows.add(new LeaderboardRow(player.getScoreboardName(), entry.getKey(), entry.getValue())));
        }

        if (rows.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("command.forthefishking.leaderboard_empty")
                    .withStyle(ChatFormatting.GRAY), false);
            return 1;
        }

        Comparator<LeaderboardRow> cmp = byWeight
                ? Comparator.comparingDouble((LeaderboardRow r) -> r.record().bestWeightGrams()).reversed()
                : Comparator.comparingDouble((LeaderboardRow r) -> r.record().bestLengthCm()).reversed();
        rows.sort(cmp);

        source.sendSuccess(() -> Component.translatable(
                byWeight ? "command.forthefishking.leaderboard_weight_title" : "command.forthefishking.leaderboard_length_title"
        ).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);

        int limit = Math.min(10, rows.size());
        for (int i = 0; i < limit; i++) {
            LeaderboardRow row = rows.get(i);
            int rank = i + 1;
            String valueText = byWeight ? row.record().formattedBestWeight() : row.record().formattedBestLength();
            ChatFormatting rankColor = rank == 1 ? ChatFormatting.GOLD : (rank == 2 ? ChatFormatting.AQUA : ChatFormatting.WHITE);
            source.sendSuccess(() -> Component.translatable(
                    "command.forthefishking.leaderboard_row",
                    rank,
                    row.playerName(),
                    FishSpecimenItem.resolveFishDisplayName(row.speciesId()),
                    valueText
            ).withStyle(rankColor), false);
        }
        return limit;
    }
}
