package za.co.neroland.nerotech.factory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

import za.co.neroland.nerotech.factory.Blueprint.Cell;
import za.co.neroland.nerotech.factory.Blueprint.Settings;
import za.co.neroland.nerotech.factory.Blueprint.SlotItem;

/**
 * A {@link Blueprint} as bytes (kept on the item) and as a text to share: {@code NT1-} and then the same
 * bytes, packed. A code may come from anybody, so every size is checked while it is read and a bad one is
 * simply no blueprint. Plain Java.
 */
public final class BlueprintCode {

    public static final String PREFIX = "NT1-";
    /** The most characters a code may have; it has to fit a packet to the server. */
    public static final int LONGEST = 30_000;

    private static final int VERSION = 1;
    private static final int MOST_BYTES = 96_000;
    private static final int MOST_TEXT = 256;
    private static final int MOST_SLOTS = 64;
    private static final int MOST_CHANNELS = 8;

    private BlueprintCode() {
    }

    /** The code of {@code blueprint}; null when it is too big to share as text. */
    public static String encode(Blueprint blueprint) {
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION, true);
        try {
            deflater.setInput(toBytes(blueprint));
            deflater.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            while (!deflater.finished()) {
                out.write(buffer, 0, deflater.deflate(buffer));
            }
            String code = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
            return code.length() > LONGEST ? null : code;
        } finally {
            deflater.end();
        }
    }

    /** Stands for one code: what was allowed for a drawing must never hold for another one made to look like it. */
    public static String fingerprint(String code) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(code.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every Java has it
        }
    }

    /** The blueprint in {@code code}; null when it is not one. */
    public static Blueprint decode(String code) {
        String text = code == null ? "" : code.strip();
        if (!text.startsWith(PREFIX) || text.length() > LONGEST) {
            return null;
        }
        Inflater inflater = new Inflater(true);
        try {
            inflater.setInput(Base64.getUrlDecoder().decode(text.substring(PREFIX.length())));
            byte[] out = new byte[MOST_BYTES];
            int length = 0;
            while (!inflater.finished()) {
                int got = inflater.inflate(out, length, out.length - length);
                if (got == 0) {
                    return null; // cut short, or bigger than any blueprint
                }
                length += got;
            }
            return fromBytes(java.util.Arrays.copyOf(out, length));
        } catch (IllegalArgumentException | DataFormatException e) {
            return null;
        } finally {
            inflater.end();
        }
    }

    public static byte[] toBytes(Blueprint blueprint) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeByte(VERSION);
            out.writeUTF(blueprint.name());
            out.writeByte(blueprint.sizeX());
            out.writeByte(blueprint.sizeY());
            out.writeByte(blueprint.sizeZ());
            out.writeByte(blueprint.front());
            out.writeShort(blueprint.blocks().size());
            for (String block : blueprint.blocks()) {
                out.writeUTF(block);
            }
            out.writeShort(blueprint.settings().size());
            for (Settings settings : blueprint.settings()) {
                out.writeByte(settings.tuning());
                out.writeByte(settings.sides().size());
                for (Map.Entry<String, Integer> side : settings.sides().entrySet()) {
                    out.writeUTF(side.getKey());
                    out.writeInt(side.getValue());
                }
                writeSlots(out, settings.filters());
                writeSlots(out, settings.pattern());
            }
            out.writeShort(blueprint.cells().size());
            for (Cell cell : blueprint.cells()) {
                out.writeByte(cell.x());
                out.writeByte(cell.y());
                out.writeByte(cell.z());
                out.writeShort(cell.block());
                out.writeShort(cell.settings());
            }
        } catch (IOException e) {
            throw new IllegalStateException(e); // writing to memory does not fail
        }
        return bytes.toByteArray();
    }

    /** The blueprint in {@code bytes}; null when they are not one. */
    public static Blueprint fromBytes(byte[] bytes) {
        if (bytes.length > MOST_BYTES) {
            return null;
        }
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readByte() != VERSION) {
                return null;
            }
            String name = text(in);
            int sizeX = in.readUnsignedByte();
            int sizeY = in.readUnsignedByte();
            int sizeZ = in.readUnsignedByte();
            int front = in.readUnsignedByte();
            int blockCount = count(in.readUnsignedShort(), Blueprint.MAX_KINDS);
            List<String> blocks = new ArrayList<>(blockCount);
            for (int i = 0; i < blockCount; i++) {
                blocks.add(text(in));
            }
            int settingCount = count(in.readUnsignedShort(), Blueprint.MAX_KINDS);
            List<Settings> settings = new ArrayList<>(settingCount);
            for (int i = 0; i < settingCount; i++) {
                int tuning = in.readUnsignedByte();
                int channels = count(in.readUnsignedByte(), MOST_CHANNELS);
                Map<String, Integer> sides = new TreeMap<>();
                for (int c = 0; c < channels; c++) {
                    sides.put(text(in), in.readInt());
                }
                settings.add(new Settings(tuning, sides, readSlots(in), readSlots(in)));
            }
            int cellCount = count(in.readUnsignedShort(), Blueprint.MAX_BLOCKS);
            List<Cell> cells = new ArrayList<>(cellCount);
            for (int i = 0; i < cellCount; i++) {
                cells.add(new Cell(in.readUnsignedByte(), in.readUnsignedByte(), in.readUnsignedByte(),
                        in.readUnsignedShort(), in.readShort()));
            }
            if (in.read() != -1) {
                return null;
            }
            Blueprint blueprint = new Blueprint(name, sizeX, sizeY, sizeZ, front, blocks, cells, settings);
            return blueprint.isValid() ? blueprint : null;
        } catch (IOException e) {
            return null;
        }
    }

    private static void writeSlots(DataOutputStream out, List<SlotItem> slots) throws IOException {
        out.writeByte(slots.size());
        for (SlotItem slot : slots) {
            out.writeByte(slot.slot());
            out.writeUTF(slot.item());
        }
    }

    private static List<SlotItem> readSlots(DataInputStream in) throws IOException {
        int size = count(in.readUnsignedByte(), MOST_SLOTS);
        List<SlotItem> slots = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            slots.add(new SlotItem(in.readUnsignedByte(), text(in)));
        }
        return slots;
    }

    private static int count(int value, int most) throws IOException {
        if (value > most) {
            throw new IOException("too many");
        }
        return value;
    }

    private static String text(DataInputStream in) throws IOException {
        String text = in.readUTF();
        if (text.length() > MOST_TEXT) {
            throw new IOException("too long");
        }
        return text;
    }
}
