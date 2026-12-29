package com.arcanegrimoires.magic;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.client.vfx.ChannelLayout;
import com.arcanegrimoires.book.Spell;
import com.arcanegrimoires.net.ChannelPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;

final class ChannelTrialChecks {
    private static void check(boolean valid) {
        if (!valid) throw new AssertionError("Ultimate channel invariant");
    }

    static void verify() {
        check(Spell.REQUIRED_LEVELS[ChannelTrial.SLOT] == 100 && ChannelTrial.TICKS == 64);
        var timing = new ChannelTrial(0);
        for (int age = 0; age <= 64; age++) check(timing.finished(ChannelTrial.TICKS - age) == (age == 64));
        int last = -1, seen = 0;
        for (int seed = 0; seed < 4096; seed++) {
            var layout = new ChannelLayout(seed * 7919, last);
            check(layout.shape() != last);
            last = layout.shape();
            seen |= 1 << last;
            for (int span : new int[]{180, 320, 444}) {
                double edge = ChannelLayout.radius(span, 240) * 1.5;
                for (int i = 0; i < 4; i++) {
                    double y = layout.y(i) * 240;
                    check(y > edge && y + edge < 240 * .805);
                    check((.5 - Math.abs(layout.x(i))) * span > edge);
                    if (i > 0) check((layout.x(i) - layout.x(i-1)) * span > 2 * edge);
                }
            }
        }
        check(seen == 255);
        check(Grimoires.ALL.size() == 12);
        for (var book : Grimoires.ALL) check(book.spells.get(ChannelTrial.SLOT).mana() == 80);
        check(ChannelTrial.Result.PERFECT.damage == 1.4F && ChannelTrial.Result.PERFECT.radius == 1.25);
        check(ChannelTrial.Result.UNSTABLE.damage == 1 && ChannelTrial.Result.UNSTABLE.radius == 1);
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            for (int pattern = 0; pattern < 256; pattern++) {
                var packet = new ChannelPacket(-73829, ChannelPacket.OPEN, pattern);
                ChannelPacket.CODEC.encode(buf, packet);
                check(ChannelPacket.CODEC.decode(buf).equals(packet));
                for (int mask = 0; mask < 16; mask++) {
                    var trial = new ChannelTrial(pattern);
                    int hits = 0;
                    for (int i = 0; i <= 4; i++) {
                        // Each prefix can be the final score if the server deadline is reached.
                        check(trial.cursor() == i);
                        check(trial.finished(0) && trial.finished(-1) && trial.finished(1) == (i == 4));
                        check(trial.result() == (hits == 4 ? ChannelTrial.Result.PERFECT :
                                hits >= 2 ? ChannelTrial.Result.UNSTABLE : ChannelTrial.Result.COLLAPSE));
                        trial.press(i+1, 1);
                        trial.press(i-1, 2);
                        trial.press(i, 0);
                        trial.press(i, 5);
                        check(trial.cursor() == i);
                        if (i == 4) {
                            check(!trial.press(i, 1) && trial.cursor() == 4);
                            break;
                        }
                        int digit = trial.digit(i);
                        check(digit == 1 + (pattern >> (2*i) & 3));
                        boolean hit = (mask & (1 << i)) != 0;
                        check(trial.press(i, hit ? digit : digit % 4 + 1) == hit);
                        if (hit) hits++;
                    }
                }
            }
        } finally {
            buf.release();
        }
        System.out.println("Ultimate nodes: verified all 256 patterns, hit masks, deadlines and packet round trips.");
    }
}
