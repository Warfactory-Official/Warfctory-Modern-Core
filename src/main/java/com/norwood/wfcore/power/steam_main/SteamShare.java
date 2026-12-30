package com.norwood.wfcore.power.steam_main;

/** Max-min fair split of what one tick carries. */
public final class SteamShare {

    private SteamShare() {}

    /** Nobody gets more than asked; what a small taker leaves is shared by the rest. */
    public static long[] split(long[] demand, long available) {
        long[] share = new long[demand.length];
        int hungry = 0;
        for (long wanted : demand) {
            if (wanted > 0) hungry++;
        }
        long left = available;
        while (hungry > 0 && left > 0) {
            long each = Math.max(1, left / hungry);
            for (int i = 0; i < demand.length && left > 0; i++) {
                long missing = demand[i] - share[i];
                if (missing <= 0) continue;
                long given = Math.min(Math.min(missing, each), left);
                share[i] += given;
                left -= given;
                if (given == missing) hungry--;
            }
        }
        return share;
    }
}
