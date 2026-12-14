package com.uniqueselect.calendar;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;
import java.util.List;

final class ReminderHelper {
    static final String EXTRA_EVENT_ID = "event_id";
    static final String EXTRA_TITLE = "event_title";
    static final String EXTRA_DATE_YMD = "event_date";
    static final String EXTRA_TIME_LABEL = "event_time";
    static final String EXTRA_LOCATION = "event_location";

    private ReminderHelper() {}

    static void scheduleAll(Context context) {
        if (context == null) return;
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        List<CalendarStore.LocalEvent> events = CalendarStore.getAllLocalEvents(context);
        long now = System.currentTimeMillis();
        for (CalendarStore.LocalEvent ev : events) {
            cancelForEvent(context, am, ev.id);
            if (ev.reminderMins < 0) continue;
            long triggerAt = computeNextTriggerMs(ev, now);
            if (triggerAt <= now) continue;

            PendingIntent pi = buildPendingIntent(context, ev, PendingIntent.FLAG_UPDATE_CURRENT);
            if (pi == null) continue;

            try {
                if (Build.VERSION.SDK_INT >= 31) {
                    if (am.canScheduleExactAlarms()) {
                        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                    } else {
                        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                    }
                } else if (Build.VERSION.SDK_INT >= 23) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                } else {
                    am.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                }
            } catch (SecurityException se) {
                if (Build.VERSION.SDK_INT >= 23) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                }
            } catch (Exception ignored) {}
        }
    }

    static void cancelForEvent(Context context, long eventId) {
        if (context == null) return;
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am != null) {
            cancelForEvent(context, am, eventId);
        }
    }

    private static void cancelForEvent(Context context, AlarmManager am, long eventId) {
        try {
            Intent intent = new Intent(context, ReminderReceiver.class);
            int flags = PendingIntent.FLAG_NO_CREATE;
            if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getBroadcast(context, reqCode(eventId), intent, flags);
            if (pi != null) {
                am.cancel(pi);
                pi.cancel();
            }
        } catch (Exception ignored) {}
    }

    private static PendingIntent buildPendingIntent(Context context, CalendarStore.LocalEvent ev, int baseFlags) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.putExtra(EXTRA_EVENT_ID, ev.id);
        intent.putExtra(EXTRA_TITLE, ev.title);
        intent.putExtra(EXTRA_DATE_YMD, ev.dateYmd);
        intent.putExtra(EXTRA_TIME_LABEL, ev.allDay ? "All day" : ev.startTime);
        intent.putExtra(EXTRA_LOCATION, ev.location);
        int flags = baseFlags;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(context, reqCode(ev.id), intent, flags);
    }

    private static int reqCode(long eventId) {
        return (int) ((eventId * 31L + 70001L) & 0x7fffffff);
    }

    static long computeNextTriggerMs(CalendarStore.LocalEvent ev, long nowMs) {
        int[] ymd = CalendarStore.parseYmd(ev.dateYmd);
        if (ymd == null) return -1;
        int hour = 9;
        int minute = 0;
        if (!ev.allDay && ev.startTime != null && ev.startTime.length() >= 5) {
            int[] hm = CalendarStore.parseHm(ev.startTime);
            if (hm != null) {
                hour = hm[0];
                minute = hm[1];
            }
        }
        Calendar base = Calendar.getInstance();
        base.set(ymd[0], ymd[1] - 1, ymd[2], hour, minute, 0);
        base.set(Calendar.MILLISECOND, 0);

        long offsetMs = (long) ev.reminderMins * 60000L;
        long trigger = base.getTimeInMillis() - offsetMs;
        if (trigger > nowMs) return trigger;

        String rep = ev.repeatRule == null ? "none" : ev.repeatRule;
        if ("none".equals(rep)) return -1;

        Calendar next = (Calendar) base.clone();
        int guard = 0;
        while (next.getTimeInMillis() - offsetMs <= nowMs && guard < 800) {
            guard++;
            if ("daily".equals(rep)) {
                next.add(Calendar.DAY_OF_MONTH, 1);
            } else if ("weekly".equals(rep)) {
                next.add(Calendar.WEEK_OF_YEAR, 1);
            } else if ("monthly".equals(rep)) {
                next = addClampedMonths(base, guard);
            } else if ("yearly".equals(rep)) {
                next = addClampedYears(base, guard);
            } else {
                return -1;
            }
        }
        long candidate = next.getTimeInMillis() - offsetMs;
        return candidate > nowMs ? candidate : -1;
    }

    private static Calendar addClampedMonths(Calendar base, int monthsToAdd) {
        Calendar c = (Calendar) base.clone();
        int origDay = base.get(Calendar.DAY_OF_MONTH);
        c.set(Calendar.DAY_OF_MONTH, 1);
        c.add(Calendar.MONTH, monthsToAdd);
        int maxDay = c.getActualMaximum(Calendar.DAY_OF_MONTH);
        c.set(Calendar.DAY_OF_MONTH, Math.min(origDay, maxDay));
        return c;
    }

    private static Calendar addClampedYears(Calendar base, int yearsToAdd) {
        Calendar c = (Calendar) base.clone();
        int origDay = base.get(Calendar.DAY_OF_MONTH);
        c.set(Calendar.DAY_OF_MONTH, 1);
        c.add(Calendar.YEAR, yearsToAdd);
        int maxDay = c.getActualMaximum(Calendar.DAY_OF_MONTH);
        c.set(Calendar.DAY_OF_MONTH, Math.min(origDay, maxDay));
        return c;
    }
}
