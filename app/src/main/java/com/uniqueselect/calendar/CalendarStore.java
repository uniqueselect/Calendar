package com.uniqueselect.calendar;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.net.Uri;
import android.provider.CalendarContract;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

final class CalendarStore {
    private static final String DB_NAME = "unique_calendar.db";
    private static final int DB_VERSION = 1;
    private static final String TABLE_EVENTS = "events";

    static final class LocalEvent {
        long id;
        String title;
        String dateYmd;
        String startTime;
        String endTime;
        boolean allDay;
        String category;
        String repeatRule;
        int reminderMins;
        String location;
        String notes;
        long createdAt;
        long updatedAt;
    }

    private static final class DbHelper extends SQLiteOpenHelper {
        private static DbHelper instance;

        static synchronized DbHelper get(Context context) {
            if (instance == null) {
                instance = new DbHelper(context.getApplicationContext());
            }
            return instance;
        }

        private DbHelper(Context context) {
            super(context, DB_NAME, null, DB_VERSION);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_EVENTS + " ("
                    + "_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "title TEXT NOT NULL,"
                    + "date_ymd TEXT NOT NULL,"
                    + "start_time TEXT NOT NULL DEFAULT '',"
                    + "end_time TEXT NOT NULL DEFAULT '',"
                    + "all_day INTEGER NOT NULL DEFAULT 0,"
                    + "category TEXT NOT NULL DEFAULT 'personal',"
                    + "repeat_rule TEXT NOT NULL DEFAULT 'none',"
                    + "reminder_mins INTEGER NOT NULL DEFAULT -1,"
                    + "location TEXT NOT NULL DEFAULT '',"
                    + "notes TEXT NOT NULL DEFAULT '',"
                    + "created_at INTEGER NOT NULL,"
                    + "updated_at INTEGER NOT NULL"
                    + ")");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_events_date ON " + TABLE_EVENTS + "(date_ymd)");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            onCreate(db);
        }
    }

    private CalendarStore() {}

    static int[] parseYmd(String ymd) {
        if (ymd == null) return null;
        String[] parts = ymd.trim().split("-");
        if (parts.length != 3) return null;
        try {
            int y = Integer.parseInt(parts[0]);
            int m = Integer.parseInt(parts[1]);
            int d = Integer.parseInt(parts[2]);
            if (y < 1900 || y > 2100 || m < 1 || m > 12 || d < 1 || d > 31) return null;
            return new int[]{y, m, d};
        } catch (Exception e) {
            return null;
        }
    }

    static int[] parseHm(String hm) {
        if (hm == null) return null;
        String[] parts = hm.trim().split(":");
        if (parts.length < 2) return null;
        try {
            int h = Integer.parseInt(parts[0]);
            int m = Integer.parseInt(parts[1]);
            if (h < 0 || h > 23 || m < 0 || m > 59) return null;
            return new int[]{h, m};
        } catch (Exception e) {
            return null;
        }
    }

    static String formatYmd(Calendar cal) {
        return String.format(Locale.US, "%04d-%02d-%02d",
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH));
    }

    static String formatHm(Calendar cal) {
        return String.format(Locale.US, "%02d:%02d",
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE));
    }

    static List<LocalEvent> getAllLocalEvents(Context context) {
        List<LocalEvent> list = new ArrayList<>();
        try {
            SQLiteDatabase db = DbHelper.get(context).getReadableDatabase();
            Cursor c = db.query(TABLE_EVENTS, null, null, null, null, null, "date_ymd ASC, start_time ASC, _id ASC");
            if (c != null) {
                try {
                    int colId = c.getColumnIndexOrThrow("_id");
                    int colTitle = c.getColumnIndexOrThrow("title");
                    int colDate = c.getColumnIndexOrThrow("date_ymd");
                    int colStart = c.getColumnIndexOrThrow("start_time");
                    int colEnd = c.getColumnIndexOrThrow("end_time");
                    int colAllDay = c.getColumnIndexOrThrow("all_day");
                    int colCat = c.getColumnIndexOrThrow("category");
                    int colRep = c.getColumnIndexOrThrow("repeat_rule");
                    int colRem = c.getColumnIndexOrThrow("reminder_mins");
                    int colLoc = c.getColumnIndexOrThrow("location");
                    int colNotes = c.getColumnIndexOrThrow("notes");
                    int colCreated = c.getColumnIndexOrThrow("created_at");
                    int colUpdated = c.getColumnIndexOrThrow("updated_at");

                    while (c.moveToNext()) {
                        LocalEvent ev = new LocalEvent();
                        ev.id = c.getLong(colId);
                        ev.title = safe(c.getString(colTitle));
                        ev.dateYmd = safe(c.getString(colDate));
                        ev.startTime = safe(c.getString(colStart));
                        ev.endTime = safe(c.getString(colEnd));
                        ev.allDay = c.getInt(colAllDay) != 0;
                        ev.category = safeOr(c.getString(colCat), "personal");
                        ev.repeatRule = safeOr(c.getString(colRep), "none");
                        ev.reminderMins = c.getInt(colRem);
                        ev.location = safe(c.getString(colLoc));
                        ev.notes = safe(c.getString(colNotes));
                        ev.createdAt = c.getLong(colCreated);
                        ev.updatedAt = c.getLong(colUpdated);
                        list.add(ev);
                    }
                } finally {
                    c.close();
                }
            }
        } catch (Exception ignored) {}
        return list;
    }

    static JSONObject loadMonthAndAgenda(Context context, int year, int month1Based,
                                         boolean hasReadCalendar, boolean hasWriteCalendar) {
        JSONObject out = new JSONObject();
        try {
            out.put("hasRead", hasReadCalendar);
            out.put("hasWrite", hasWriteCalendar);

            Calendar monthStart = Calendar.getInstance();
            monthStart.set(year, month1Based - 1, 1, 0, 0, 0);
            monthStart.set(Calendar.MILLISECOND, 0);

            Calendar gridStart = (Calendar) monthStart.clone();
            gridStart.add(Calendar.DAY_OF_MONTH, -7);

            Calendar gridEnd = (Calendar) monthStart.clone();
            gridEnd.add(Calendar.MONTH, 1);
            gridEnd.add(Calendar.DAY_OF_MONTH, 7);
            gridEnd.set(Calendar.HOUR_OF_DAY, 23);
            gridEnd.set(Calendar.MINUTE, 59);
            gridEnd.set(Calendar.SECOND, 59);

            Calendar now = Calendar.getInstance();
            Calendar agendaStart = (Calendar) now.clone();
            agendaStart.add(Calendar.DAY_OF_MONTH, -30);
            agendaStart.set(Calendar.HOUR_OF_DAY, 0);
            agendaStart.set(Calendar.MINUTE, 0);
            agendaStart.set(Calendar.SECOND, 0);

            Calendar agendaEnd = (Calendar) now.clone();
            agendaEnd.add(Calendar.DAY_OF_MONTH, 180);
            agendaEnd.set(Calendar.HOUR_OF_DAY, 23);
            agendaEnd.set(Calendar.MINUTE, 59);
            agendaEnd.set(Calendar.SECOND, 59);

            long minMs = Math.min(gridStart.getTimeInMillis(), agendaStart.getTimeInMillis());
            long maxMs = Math.max(gridEnd.getTimeInMillis(), agendaEnd.getTimeInMillis());

            Calendar minCal = Calendar.getInstance();
            minCal.setTimeInMillis(minMs);
            Calendar maxCal = Calendar.getInstance();
            maxCal.setTimeInMillis(maxMs);

            String minYmd = formatYmd(minCal);
            String maxYmd = formatYmd(maxCal);

            List<LocalEvent> localBase = getAllLocalEvents(context);
            List<JSONObject> merged = new ArrayList<>();

            for (LocalEvent ev : localBase) {
                expandLocalEvent(ev, minYmd, maxYmd, merged);
            }

            int deviceEventCount = 0;
            JSONArray writableCalendars = new JSONArray();
            if (hasReadCalendar) {
                writableCalendars = queryDeviceCalendars(context);
                List<JSONObject> deviceItems = queryDeviceInstances(context, minMs, maxMs);
                deviceEventCount = deviceItems.size();
                merged.addAll(deviceItems);
            }

            Collections.sort(merged, new Comparator<JSONObject>() {
                @Override
                public int compare(JSONObject a, JSONObject b) {
                    String da = a.optString("dateYmd", "");
                    String db = b.optString("dateYmd", "");
                    int c = da.compareTo(db);
                    if (c != 0) return c;
                    boolean aa = a.optBoolean("allDay", false);
                    boolean ba = b.optBoolean("allDay", false);
                    if (aa != ba) return aa ? -1 : 1;
                    String sa = a.optString("startTime", "");
                    String sb = b.optString("startTime", "");
                    c = sa.compareTo(sb);
                    if (c != 0) return c;
                    return a.optString("title", "").compareToIgnoreCase(b.optString("title", ""));
                }
            });

            JSONArray arr = new JSONArray();
            for (JSONObject item : merged) {
                arr.put(item);
            }

            out.put("events", arr);
            out.put("localBaseCount", localBase.size());
            out.put("deviceCount", deviceEventCount);
            out.put("calendars", writableCalendars);
        } catch (Exception ignored) {}
        return out;
    }

    private static void expandLocalEvent(LocalEvent ev, String minYmd, String maxYmd, List<JSONObject> out) {
        int[] ymd = parseYmd(ev.dateYmd);
        if (ymd == null) return;
        String rep = ev.repeatRule == null ? "none" : ev.repeatRule;

        if ("none".equals(rep)) {
            if (ev.dateYmd.compareTo(minYmd) >= 0 && ev.dateYmd.compareTo(maxYmd) <= 0) {
                out.add(localToJson(ev, ev.dateYmd));
            }
            return;
        }

        Calendar base = Calendar.getInstance();
        base.set(ymd[0], ymd[1] - 1, ymd[2], 12, 0, 0);
        base.set(Calendar.MILLISECOND, 0);

        int[] minParts = parseYmd(minYmd);
        int[] maxParts = parseYmd(maxYmd);
        if (minParts == null || maxParts == null) return;

        Calendar cur = (Calendar) base.clone();
        int step = 0;
        int maxSteps = 2000;
        while (step < maxSteps) {
            String curYmd = formatYmd(cur);
            if (curYmd.compareTo(maxYmd) > 0) break;
            if (curYmd.compareTo(minYmd) >= 0) {
                out.add(localToJson(ev, curYmd));
            }
            step++;
            if ("daily".equals(rep)) {
                cur.add(Calendar.DAY_OF_MONTH, 1);
            } else if ("weekly".equals(rep)) {
                cur.add(Calendar.WEEK_OF_YEAR, 1);
            } else if ("monthly".equals(rep)) {
                cur = (Calendar) base.clone();
                int origDay = base.get(Calendar.DAY_OF_MONTH);
                cur.set(Calendar.DAY_OF_MONTH, 1);
                cur.add(Calendar.MONTH, step);
                cur.set(Calendar.DAY_OF_MONTH, Math.min(origDay, cur.getActualMaximum(Calendar.DAY_OF_MONTH)));
            } else if ("yearly".equals(rep)) {
                cur = (Calendar) base.clone();
                int origDay = base.get(Calendar.DAY_OF_MONTH);
                cur.set(Calendar.DAY_OF_MONTH, 1);
                cur.add(Calendar.YEAR, step);
                cur.set(Calendar.DAY_OF_MONTH, Math.min(origDay, cur.getActualMaximum(Calendar.DAY_OF_MONTH)));
            } else {
                break;
            }
        }
    }

    private static JSONObject localToJson(LocalEvent ev, String occYmd) {
        JSONObject obj = new JSONObject();
        try {
            obj.put("id", "loc_" + ev.id);
            obj.put("rawId", ev.id);
            obj.put("source", "local");
            obj.put("title", ev.title);
            obj.put("dateYmd", occYmd);
            obj.put("baseDateYmd", ev.dateYmd);
            obj.put("startTime", ev.startTime);
            obj.put("endTime", ev.endTime);
            obj.put("allDay", ev.allDay);
            obj.put("category", ev.category);
            obj.put("repeatRule", ev.repeatRule);
            obj.put("reminderMins", ev.reminderMins);
            obj.put("location", ev.location);
            obj.put("notes", ev.notes);
            obj.put("calendarName", "Private on Device");
            obj.put("readOnly", false);
        } catch (Exception ignored) {}
        return obj;
    }

    private static JSONArray queryDeviceCalendars(Context context) {
        JSONArray arr = new JSONArray();
        try {
            ContentResolver cr = context.getContentResolver();
            String[] cols = {
                    CalendarContract.Calendars._ID,
                    CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                    CalendarContract.Calendars.ACCOUNT_NAME,
                    CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
                    CalendarContract.Calendars.CALENDAR_COLOR,
                    CalendarContract.Calendars.VISIBLE
            };
            Cursor c = cr.query(CalendarContract.Calendars.CONTENT_URI, cols, null, null, null);
            if (c != null) {
                try {
                    int idCol = c.getColumnIndex(CalendarContract.Calendars._ID);
                    int nameCol = c.getColumnIndex(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME);
                    int accCol = c.getColumnIndex(CalendarContract.Calendars.ACCOUNT_NAME);
                    int accessCol = c.getColumnIndex(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL);
                    int colorCol = c.getColumnIndex(CalendarContract.Calendars.CALENDAR_COLOR);
                    int visCol = c.getColumnIndex(CalendarContract.Calendars.VISIBLE);
                    while (c.moveToNext()) {
                        int access = accessCol >= 0 ? c.getInt(accessCol) : 0;
                        int visible = visCol >= 0 ? c.getInt(visCol) : 1;
                        if (visible == 0) continue;
                        if (access >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR) {
                            JSONObject o = new JSONObject();
                            o.put("id", c.getLong(idCol));
                            String name = nameCol >= 0 ? safe(c.getString(nameCol)) : "";
                            if (name.isEmpty() && accCol >= 0) name = safe(c.getString(accCol));
                            if (name.isEmpty()) name = "Device Calendar";
                            o.put("name", name);
                            if (colorCol >= 0) {
                                o.put("color", String.format(Locale.US, "#%06X", (0xFFFFFF & c.getInt(colorCol))));
                            }
                            arr.put(o);
                        }
                    }
                } finally {
                    c.close();
                }
            }
        } catch (Exception ignored) {}
        return arr;
    }

    private static List<JSONObject> queryDeviceInstances(Context context, long startMs, long endMs) {
        List<JSONObject> list = new ArrayList<>();
        try {
            ContentResolver cr = context.getContentResolver();
            Uri.Builder builder = CalendarContract.Instances.CONTENT_URI.buildUpon();
            ContentUris.appendId(builder, startMs);
            ContentUris.appendId(builder, endMs);

            String[] cols = {
                    CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.ALL_DAY,
                    CalendarContract.Instances.EVENT_LOCATION,
                    CalendarContract.Instances.DESCRIPTION,
                    CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
                    CalendarContract.Instances.CALENDAR_COLOR,
                    CalendarContract.Instances.CALENDAR_ACCESS_LEVEL,
                    CalendarContract.Instances.RRULE
            };

            Cursor c = cr.query(builder.build(), cols, null, null, CalendarContract.Instances.BEGIN + " ASC");
            if (c != null) {
                try {
                    int idCol = c.getColumnIndex(CalendarContract.Instances.EVENT_ID);
                    int titleCol = c.getColumnIndex(CalendarContract.Instances.TITLE);
                    int beginCol = c.getColumnIndex(CalendarContract.Instances.BEGIN);
                    int endCol = c.getColumnIndex(CalendarContract.Instances.END);
                    int allDayCol = c.getColumnIndex(CalendarContract.Instances.ALL_DAY);
                    int locCol = c.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION);
                    int descCol = c.getColumnIndex(CalendarContract.Instances.DESCRIPTION);
                    int calNameCol = c.getColumnIndex(CalendarContract.Instances.CALENDAR_DISPLAY_NAME);
                    int colorCol = c.getColumnIndex(CalendarContract.Instances.CALENDAR_COLOR);
                    int accessCol = c.getColumnIndex(CalendarContract.Instances.CALENDAR_ACCESS_LEVEL);
                    int rruleCol = c.getColumnIndex(CalendarContract.Instances.RRULE);

                    TimeZone localTz = TimeZone.getDefault();
                    TimeZone utcTz = TimeZone.getTimeZone("UTC");

                    while (c.moveToNext()) {
                        long eventId = idCol >= 0 ? c.getLong(idCol) : 0L;
                        String title = titleCol >= 0 ? safe(c.getString(titleCol)) : "";
                        if (title.isEmpty()) title = "(No title)";
                        long begin = beginCol >= 0 ? c.getLong(beginCol) : 0L;
                        long end = endCol >= 0 ? c.getLong(endCol) : begin;
                        boolean allDay = allDayCol >= 0 && c.getInt(allDayCol) != 0;

                        Calendar startCal = Calendar.getInstance(allDay ? utcTz : localTz);
                        startCal.setTimeInMillis(begin);
                        Calendar endCal = Calendar.getInstance(allDay ? utcTz : localTz);
                        endCal.setTimeInMillis(end);

                        String dateYmd = formatYmd(startCal);
                        String startHm = allDay ? "" : formatHm(startCal);
                        String endHm = allDay ? "" : formatHm(endCal);

                        int access = accessCol >= 0 ? c.getInt(accessCol) : 0;
                        boolean readOnly = access < CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR;

                        String rrule = rruleCol >= 0 ? safe(c.getString(rruleCol)) : "";
                        String rep = "none";
                        if (rrule.contains("FREQ=DAILY")) rep = "daily";
                        else if (rrule.contains("FREQ=WEEKLY")) rep = "weekly";
                        else if (rrule.contains("FREQ=MONTHLY")) rep = "monthly";
                        else if (rrule.contains("FREQ=YEARLY")) rep = "yearly";

                        JSONObject obj = new JSONObject();
                        obj.put("id", "dev_" + eventId);
                        obj.put("rawId", eventId);
                        obj.put("source", "device");
                        obj.put("title", title);
                        obj.put("dateYmd", dateYmd);
                        obj.put("baseDateYmd", dateYmd);
                        obj.put("startTime", startHm);
                        obj.put("endTime", endHm);
                        obj.put("allDay", allDay);
                        obj.put("category", "device");
                        obj.put("repeatRule", rep);
                        obj.put("reminderMins", -1);
                        obj.put("location", locCol >= 0 ? safe(c.getString(locCol)) : "");
                        obj.put("notes", descCol >= 0 ? safe(c.getString(descCol)) : "");
                        obj.put("calendarName", calNameCol >= 0 ? safeOr(c.getString(calNameCol), "Device Calendar") : "Device Calendar");
                        if (colorCol >= 0) {
                            obj.put("calColor", String.format(Locale.US, "#%06X", (0xFFFFFF & c.getInt(colorCol))));
                        }
                        obj.put("readOnly", readOnly);
                        list.add(obj);
                    }
                } finally {
                    c.close();
                }
            }
        } catch (Exception ignored) {}
        return list;
    }

    static JSONObject saveEvent(Context context, String jsonStr, boolean hasWriteCalendar) {
        JSONObject res = new JSONObject();
        try {
            JSONObject req = new JSONObject(jsonStr);
            String title = safe(req.optString("title")).trim();
            String dateYmd = safe(req.optString("dateYmd")).trim();
            String startTime = safe(req.optString("startTime")).trim();
            String endTime = safe(req.optString("endTime")).trim();
            boolean allDay = req.optBoolean("allDay", false);
            String category = safeOr(req.optString("category"), "personal");
            String repeatRule = safeOr(req.optString("repeatRule"), "none");
            int reminderMins = req.optInt("reminderMins", -1);
            String location = safe(req.optString("location")).trim();
            String notes = safe(req.optString("notes")).trim();
            String editId = safe(req.optString("id")).trim();
            long targetCalendarId = req.optLong("targetCalendarId", -1L);

            if (title.isEmpty()) {
                res.put("ok", false);
                res.put("error", "Please enter an event title.");
                return res;
            }
            if (parseYmd(dateYmd) == null) {
                res.put("ok", false);
                res.put("error", "Please choose a valid date.");
                return res;
            }
            if (!allDay) {
                if (parseHm(startTime) == null) startTime = "09:00";
                if (parseHm(endTime) == null) endTime = addOneHour(startTime);
            } else {
                startTime = "";
                endTime = "";
            }

            if (editId.startsWith("dev_") || (editId.isEmpty() && targetCalendarId > 0)) {
                if (!hasWriteCalendar) {
                    res.put("ok", false);
                    res.put("error", "Calendar write permission is required to save to device calendar.");
                    return res;
                }
                long devId = editId.startsWith("dev_") ? parseLongSafe(editId.substring(4), -1L) : -1L;
                boolean saved = saveDeviceEvent(context, devId, targetCalendarId, title, dateYmd,
                        startTime, endTime, allDay, repeatRule, reminderMins, location, notes);
                res.put("ok", saved);
                if (!saved) res.put("error", "Could not write to device calendar.");
                return res;
            }

            long localId = editId.startsWith("loc_") ? parseLongSafe(editId.substring(4), -1L) : -1L;
            long now = System.currentTimeMillis();
            ContentValues cv = new ContentValues();
            cv.put("title", title);
            cv.put("date_ymd", dateYmd);
            cv.put("start_time", startTime);
            cv.put("end_time", endTime);
            cv.put("all_day", allDay ? 1 : 0);
            cv.put("category", category);
            cv.put("repeat_rule", repeatRule);
            cv.put("reminder_mins", reminderMins);
            cv.put("location", location);
            cv.put("notes", notes);
            cv.put("updated_at", now);

            SQLiteDatabase db = DbHelper.get(context).getWritableDatabase();
            if (localId > 0) {
                int updated = db.update(TABLE_EVENTS, cv, "_id=?", new String[]{String.valueOf(localId)});
                if (updated == 0) {
                    cv.put("created_at", now);
                    localId = db.insert(TABLE_EVENTS, null, cv);
                }
            } else {
                cv.put("created_at", now);
                localId = db.insert(TABLE_EVENTS, null, cv);
            }

            ReminderHelper.scheduleAll(context);
            res.put("ok", localId > 0);
            res.put("id", "loc_" + localId);
        } catch (Exception e) {
            try {
                res.put("ok", false);
                res.put("error", "Failed to save event.");
            } catch (Exception ignored) {}
        }
        return res;
    }

    private static boolean saveDeviceEvent(Context context, long eventId, long calendarId,
                                           String title, String dateYmd, String startTime, String endTime,
                                           boolean allDay, String repeatRule, int reminderMins,
                                           String location, String notes) {
        try {
            int[] ymd = parseYmd(dateYmd);
            if (ymd == null) return false;
            ContentResolver cr = context.getContentResolver();

            long startMs;
            long endMs;
            String tzId;
            if (allDay) {
                Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
                c.set(ymd[0], ymd[1] - 1, ymd[2], 0, 0, 0);
                c.set(Calendar.MILLISECOND, 0);
                startMs = c.getTimeInMillis();
                endMs = startMs + 86400000L;
                tzId = "UTC";
            } else {
                int[] sh = parseHm(startTime);
                int[] eh = parseHm(endTime);
                Calendar s = Calendar.getInstance();
                s.set(ymd[0], ymd[1] - 1, ymd[2], sh != null ? sh[0] : 9, sh != null ? sh[1] : 0, 0);
                s.set(Calendar.MILLISECOND, 0);
                Calendar e = Calendar.getInstance();
                e.set(ymd[0], ymd[1] - 1, ymd[2], eh != null ? eh[0] : 10, eh != null ? eh[1] : 0, 0);
                e.set(Calendar.MILLISECOND, 0);
                if (e.getTimeInMillis() <= s.getTimeInMillis()) {
                    e.setTimeInMillis(s.getTimeInMillis() + 3600000L);
                }
                startMs = s.getTimeInMillis();
                endMs = e.getTimeInMillis();
                tzId = TimeZone.getDefault().getID();
            }

            ContentValues cv = new ContentValues();
            cv.put(CalendarContract.Events.TITLE, title);
            cv.put(CalendarContract.Events.DTSTART, startMs);
            cv.put(CalendarContract.Events.DTEND, endMs);
            cv.put(CalendarContract.Events.ALL_DAY, allDay ? 1 : 0);
            cv.put(CalendarContract.Events.EVENT_TIMEZONE, tzId);
            cv.put(CalendarContract.Events.EVENT_LOCATION, location);
            cv.put(CalendarContract.Events.DESCRIPTION, notes);

            String rrule = toRrule(repeatRule);
            if (rrule != null) {
                cv.put(CalendarContract.Events.RRULE, rrule);
            } else {
                cv.putNull(CalendarContract.Events.RRULE);
            }

            if (eventId > 0) {
                Uri updateUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId);
                int rows = cr.update(updateUri, cv, null, null);
                return rows > 0;
            } else {
                if (calendarId <= 0) return false;
                cv.put(CalendarContract.Events.CALENDAR_ID, calendarId);
                Uri inserted = cr.insert(CalendarContract.Events.CONTENT_URI, cv);
                if (inserted != null && reminderMins >= 0) {
                    try {
                        long newId = Long.parseLong(inserted.getLastPathSegment());
                        ContentValues rem = new ContentValues();
                        rem.put(CalendarContract.Reminders.EVENT_ID, newId);
                        rem.put(CalendarContract.Reminders.MINUTES, reminderMins);
                        rem.put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT);
                        cr.insert(CalendarContract.Reminders.CONTENT_URI, rem);
                    } catch (Exception ignored) {}
                }
                return inserted != null;
            }
        } catch (Exception e) {
            return false;
        }
    }

    static boolean deleteEvent(Context context, String id, boolean hasWriteCalendar) {
        if (id == null || id.isEmpty()) return false;
        if (id.startsWith("loc_")) {
            long rawId = parseLongSafe(id.substring(4), -1L);
            if (rawId <= 0) return false;
            try {
                ReminderHelper.cancelForEvent(context, rawId);
                SQLiteDatabase db = DbHelper.get(context).getWritableDatabase();
                int deleted = db.delete(TABLE_EVENTS, "_id=?", new String[]{String.valueOf(rawId)});
                ReminderHelper.scheduleAll(context);
                return deleted > 0;
            } catch (Exception e) {
                return false;
            }
        }
        if (id.startsWith("dev_") && hasWriteCalendar) {
            long rawId = parseLongSafe(id.substring(4), -1L);
            if (rawId <= 0) return false;
            try {
                Uri uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, rawId);
                return context.getContentResolver().delete(uri, null, null) > 0;
            } catch (Exception e) {
                return false;
            }
        }
        return false;
    }

    static String exportLocalEventsIcs(Context context) {
        List<LocalEvent> events = getAllLocalEvents(context);
        StringBuilder sb = new StringBuilder();
        sb.append("BEGIN:VCALENDAR\r\n");
        sb.append("VERSION:2.0\r\n");
        sb.append("PRODID:-//Unique Select//Calendar 1.0//EN\r\n");
        sb.append("CALSCALE:GREGORIAN\r\n");

        SimpleDateFormat stampFmt = new SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US);
        stampFmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        String nowStamp = stampFmt.format(new Date());

        for (LocalEvent ev : events) {
            int[] ymd = parseYmd(ev.dateYmd);
            if (ymd == null) continue;
            sb.append("BEGIN:VEVENT\r\n");
            sb.append("UID:us-cal-").append(ev.id).append("@uniqueselect.local\r\n");
            sb.append("DTSTAMP:").append(nowStamp).append("\r\n");

            if (ev.allDay) {
                String dStr = String.format(Locale.US, "%04d%02d%02d", ymd[0], ymd[1], ymd[2]);
                Calendar next = Calendar.getInstance();
                next.set(ymd[0], ymd[1] - 1, ymd[2], 12, 0, 0);
                next.add(Calendar.DAY_OF_MONTH, 1);
                String dEnd = String.format(Locale.US, "%04d%02d%02d",
                        next.get(Calendar.YEAR), next.get(Calendar.MONTH) + 1, next.get(Calendar.DAY_OF_MONTH));
                sb.append("DTSTART;VALUE=DATE:").append(dStr).append("\r\n");
                sb.append("DTEND;VALUE=DATE:").append(dEnd).append("\r\n");
            } else {
                int[] sh = parseHm(ev.startTime);
                int[] eh = parseHm(ev.endTime);
                String sHm = String.format(Locale.US, "%02d%02d00", sh != null ? sh[0] : 9, sh != null ? sh[1] : 0);
                String eHm = String.format(Locale.US, "%02d%02d00", eh != null ? eh[0] : 10, eh != null ? eh[1] : 0);
                String dStr = String.format(Locale.US, "%04d%02d%02d", ymd[0], ymd[1], ymd[2]);
                sb.append("DTSTART:").append(dStr).append("T").append(sHm).append("\r\n");
                sb.append("DTEND:").append(dStr).append("T").append(eHm).append("\r\n");
            }

            sb.append("SUMMARY:").append(escapeIcs(ev.title)).append("\r\n");
            if (!ev.location.isEmpty()) sb.append("LOCATION:").append(escapeIcs(ev.location)).append("\r\n");
            if (!ev.notes.isEmpty()) sb.append("DESCRIPTION:").append(escapeIcs(ev.notes)).append("\r\n");
            if (!ev.category.isEmpty()) sb.append("CATEGORIES:").append(escapeIcs(ev.category.toUpperCase(Locale.US))).append("\r\n");
            String rrule = toRrule(ev.repeatRule);
            if (rrule != null) sb.append("RRULE:").append(rrule).append("\r\n");
            sb.append("END:VEVENT\r\n");
        }
        sb.append("END:VCALENDAR\r\n");
        return sb.toString();
    }

    static int importIcs(Context context, String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) return 0;
        String unfolded = rawText.replace("\r\n ", "").replace("\r\n\t", "")
                .replace("\n ", "").replace("\n\t", "");
        String[] lines = unfolded.split("\\r?\\n");

        int imported = 0;
        boolean inEvent = false;
        String title = "";
        String dateYmd = "";
        String startTime = "";
        String endTime = "";
        boolean allDay = false;
        String location = "";
        String notes = "";
        String repeatRule = "none";
        String category = "personal";

        SQLiteDatabase db = DbHelper.get(context).getWritableDatabase();
        long now = System.currentTimeMillis();

        for (String line : lines) {
            if (line == null) continue;
            String trimmed = line.trim();
            if ("BEGIN:VEVENT".equalsIgnoreCase(trimmed)) {
                inEvent = true;
                title = "";
                dateYmd = "";
                startTime = "";
                endTime = "";
                allDay = false;
                location = "";
                notes = "";
                repeatRule = "none";
                category = "personal";
                continue;
            }
            if ("END:VEVENT".equalsIgnoreCase(trimmed)) {
                if (inEvent && !dateYmd.isEmpty()) {
                    if (title.isEmpty()) title = "Imported Event";
                    ContentValues cv = new ContentValues();
                    cv.put("title", title);
                    cv.put("date_ymd", dateYmd);
                    cv.put("start_time", allDay ? "" : (startTime.isEmpty() ? "09:00" : startTime));
                    cv.put("end_time", allDay ? "" : (endTime.isEmpty() ? addOneHour(startTime.isEmpty() ? "09:00" : startTime) : endTime));
                    cv.put("all_day", allDay ? 1 : 0);
                    cv.put("category", category);
                    cv.put("repeat_rule", repeatRule);
                    cv.put("reminder_mins", -1);
                    cv.put("location", location);
                    cv.put("notes", notes);
                    cv.put("created_at", now);
                    cv.put("updated_at", now);
                    if (db.insert(TABLE_EVENTS, null, cv) > 0) imported++;
                }
                inEvent = false;
                continue;
            }
            if (!inEvent) continue;

            int colon = trimmed.indexOf(':');
            if (colon <= 0) continue;
            String keyPart = trimmed.substring(0, colon).toUpperCase(Locale.US);
            String val = trimmed.substring(colon + 1);
            String baseKey = keyPart.contains(";") ? keyPart.substring(0, keyPart.indexOf(';')) : keyPart;

            if ("SUMMARY".equals(baseKey)) {
                title = unescapeIcs(val).trim();
            } else if ("LOCATION".equals(baseKey)) {
                location = unescapeIcs(val).trim();
            } else if ("DESCRIPTION".equals(baseKey)) {
                notes = unescapeIcs(val).trim();
            } else if ("CATEGORIES".equals(baseKey)) {
                String cat = unescapeIcs(val).trim().toLowerCase(Locale.US);
                if ("work".equals(cat) || "birthday".equals(cat) || "health".equals(cat) || "task".equals(cat)) {
                    category = cat;
                }
            } else if ("RRULE".equals(baseKey)) {
                String upper = val.toUpperCase(Locale.US);
                if (upper.contains("FREQ=DAILY")) repeatRule = "daily";
                else if (upper.contains("FREQ=WEEKLY")) repeatRule = "weekly";
                else if (upper.contains("FREQ=MONTHLY")) repeatRule = "monthly";
                else if (upper.contains("FREQ=YEARLY")) repeatRule = "yearly";
            } else if ("DTSTART".equals(baseKey)) {
                String[] parsed = parseIcsDateTime(val);
                if (parsed != null) {
                    dateYmd = parsed[0];
                    startTime = parsed[1];
                    if (keyPart.contains("VALUE=DATE") || val.trim().length() == 8) {
                        allDay = true;
                        startTime = "";
                    }
                }
            } else if ("DTEND".equals(baseKey)) {
                String[] parsed = parseIcsDateTime(val);
                if (parsed != null && !parsed[1].isEmpty()) {
                    endTime = parsed[1];
                }
            }
        }
        if (imported > 0) {
            ReminderHelper.scheduleAll(context);
        }
        return imported;
    }

    private static String[] parseIcsDateTime(String raw) {
        if (raw == null) return null;
        String clean = raw.trim();
        if (clean.length() < 8) return null;
        try {
            String y = clean.substring(0, 4);
            String m = clean.substring(4, 6);
            String d = clean.substring(6, 8);
            String ymd = y + "-" + m + "-" + d;
            if (parseYmd(ymd) == null) return null;
            String hm = "";
            if (clean.length() >= 13 && (clean.charAt(8) == 'T' || clean.charAt(8) == 't')) {
                hm = clean.substring(9, 11) + ":" + clean.substring(11, 13);
                if (parseHm(hm) == null) hm = "";
            }
            return new String[]{ymd, hm};
        } catch (Exception e) {
            return null;
        }
    }

    private static String toRrule(String repeatRule) {
        if ("daily".equals(repeatRule)) return "FREQ=DAILY";
        if ("weekly".equals(repeatRule)) return "FREQ=WEEKLY";
        if ("monthly".equals(repeatRule)) return "FREQ=MONTHLY";
        if ("yearly".equals(repeatRule)) return "FREQ=YEARLY";
        return null;
    }

    private static String addOneHour(String startHm) {
        int[] hm = parseHm(startHm);
        if (hm == null) return "10:00";
        int h = (hm[0] + 1) % 24;
        return String.format(Locale.US, "%02d:%02d", h, hm[1]);
    }

    private static String escapeIcs(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace(";", "\\;")
                .replace(",", "\\,")
                .replace("\r\n", "\\n")
                .replace("\n", "\\n");
    }

    private static String unescapeIcs(String s) {
        if (s == null) return "";
        return s.replace("\\n", "\n")
                .replace("\\,", ",")
                .replace("\\;", ";")
                .replace("\\\\", "\\");
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private static String safeOr(String s, String fallback) {
        return (s == null || s.trim().isEmpty()) ? fallback : s.trim();
    }

    private static long parseLongSafe(String s, long fallback) {
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return fallback;
        }
    }
}
