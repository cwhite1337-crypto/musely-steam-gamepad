package com.musely.gamepad;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;

/** Per-game notes with sections (one note each) and tags, kept in SharedPreferences. */
final class NotesStore {
    static final class Note {
        String id = UUID.randomUUID().toString();
        String title = "";
        String body = "";
        List<String> tags = new ArrayList<>();
        long updated = System.currentTimeMillis();
    }

    private static final String PREFIX = "notes2:";
    private static final String LEGACY_PREFIX = "notes:";
    private static final String LEGACY_GENERAL = "steam_notes";

    private final SharedPreferences prefs;

    NotesStore(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    List<Note> list(String game) {
        List<Note> notes = read(game);
        Collections.sort(notes, (a, b) -> Long.compare(b.updated, a.updated));
        return notes;
    }

    Note create(String game) {
        Note note = new Note();
        List<Note> notes = read(game);
        notes.add(note);
        write(game, notes);
        return note;
    }

    void save(String game, Note note) {
        List<Note> notes = read(game);
        boolean found = false;
        for (int i = 0; i < notes.size(); i++) {
            if (notes.get(i).id.equals(note.id)) {
                notes.set(i, note);
                found = true;
            }
        }
        if (!found) {
            notes.add(note);
        }
        write(game, notes);
    }

    void delete(String game, String id) {
        List<Note> notes = read(game);
        for (int i = notes.size() - 1; i >= 0; i--) {
            if (notes.get(i).id.equals(id)) {
                notes.remove(i);
            }
        }
        write(game, notes);
    }

    List<String> tags(String game) {
        TreeSet<String> tags = new TreeSet<>();
        for (Note note : read(game)) {
            tags.addAll(note.tags);
        }
        return new ArrayList<>(tags);
    }

    /** Games that have at least one note. The general notes use the empty name. */
    List<String> games() {
        TreeSet<String> games = new TreeSet<>();
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            String key = entry.getKey();
            if (key.startsWith(PREFIX) && !read(key.substring(PREFIX.length())).isEmpty()) {
                games.add(key.substring(PREFIX.length()));
            } else if (key.startsWith(LEGACY_PREFIX) && entry.getValue() instanceof String
                    && !((String) entry.getValue()).trim().isEmpty()) {
                games.add(key.substring(LEGACY_PREFIX.length()));
            }
        }
        return new ArrayList<>(games);
    }

    /** Splits "boss, Quest  puzzle" into normalised, de-duplicated tags. */
    static List<String> parseTags(String raw) {
        TreeSet<String> tags = new TreeSet<>();
        for (String piece : raw.split("[,\\s]+")) {
            String tag = piece.replace("#", "").trim().toLowerCase(Locale.ROOT);
            if (!tag.isEmpty()) {
                tags.add(tag.length() > 24 ? tag.substring(0, 24) : tag);
            }
        }
        return new ArrayList<>(tags);
    }

    private List<Note> read(String game) {
        List<Note> notes = new ArrayList<>();
        String raw = prefs.getString(PREFIX + game, null);
        if (raw == null) {
            return migrate(game);
        }
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                Note note = new Note();
                note.id = item.getString("id");
                note.title = item.optString("title");
                note.body = item.optString("body");
                note.updated = item.optLong("updated");
                JSONArray tags = item.optJSONArray("tags");
                for (int t = 0; tags != null && t < tags.length(); t++) {
                    note.tags.add(tags.getString(t));
                }
                notes.add(note);
            }
        } catch (JSONException ignored) {
            // A damaged entry is treated as empty rather than crashing the app.
        }
        return notes;
    }

    /** Older versions stored one plain string per game; carry it over as a first note. */
    private List<Note> migrate(String game) {
        List<Note> notes = new ArrayList<>();
        String legacy = prefs.getString(
                game.isEmpty() ? LEGACY_GENERAL : LEGACY_PREFIX + game, "");
        if (!legacy.trim().isEmpty()) {
            Note note = new Note();
            note.title = "Notes";
            note.body = legacy;
            notes.add(note);
            write(game, notes);
        }
        return notes;
    }

    private void write(String game, List<Note> notes) {
        JSONArray array = new JSONArray();
        try {
            for (Note note : notes) {
                JSONObject item = new JSONObject();
                item.put("id", note.id);
                item.put("title", note.title);
                item.put("body", note.body);
                item.put("updated", note.updated);
                item.put("tags", new JSONArray(note.tags));
                array.put(item);
            }
        } catch (JSONException error) {
            return;
        }
        prefs.edit().putString(PREFIX + game, array.toString()).apply();
    }
}
