import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/**
 * Переименовывает классы Minecraft в официальные имена и методы/поля в SRG.
 *
 * Такой jar нужен для компиляции мода: он написан на официальных именах классов
 * (net.minecraft.client.Minecraft) и SRG-именах членов (m_91087_), как и Forge
 * в продакшене.
 *
 * Аргументы: входной.jar выходной.jar mappings.tsv
 * Формат mappings.tsv (табуляция):
 *   C  obfClass            officialClass
 *   F  obfOwner            obfName   srgName
 *   M  obfOwner            obfName   obfDesc   srgName
 */
public final class Remap {
    private static final Map<String, String> CLASSES = new HashMap<>();
    private static final Map<String, String> FIELDS = new HashMap<>();
    private static final Map<String, String> METHODS = new HashMap<>();

    public static void main(String[] args) throws Exception {
        if (args.length != 3) {
            System.err.println("usage: Remap <in.jar> <out.jar> <mappings.tsv>");
            System.exit(2);
        }
        load(Path.of(args[2]));
        System.out.println("mappings: classes=" + CLASSES.size() + " fields=" + FIELDS.size()
                + " methods=" + METHODS.size());
        remap(Path.of(args[0]), Path.of(args[1]));
    }

    private static void load(Path file) throws IOException {
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (line.isEmpty()) {
                continue;
            }
            String[] parts = line.split("\t", -1);
            switch (parts[0]) {
                case "C" -> CLASSES.put(parts[1], parts[2]);
                case "F" -> FIELDS.put(parts[1] + "." + parts[2], parts[3]);
                case "M" -> METHODS.put(parts[1] + "." + parts[2] + parts[3], parts[4]);
                default -> throw new IllegalArgumentException("bad mapping line: " + line);
            }
        }
    }

    private static void remap(Path input, Path output) throws IOException {
        Mapping mapping = new Mapping();
        int classes = 0;
        int copied = 0;
        Files.createDirectories(output.toAbsolutePath().getParent());
        try (ZipInputStream in = new ZipInputStream(new BufferedInputStream(Files.newInputStream(input)));
             ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(output)))) {
            ZipEntry entry;
            byte[] buffer = new byte[1 << 16];
            while ((entry = in.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                byte[] data = readAll(in, buffer);
                String name = entry.getName();
                if (!name.endsWith(".class") || name.startsWith("META-INF/")) {
                    write(out, name, data);
                    copied++;
                    continue;
                }
                String internal = name.substring(0, name.length() - ".class".length());
                String renamed = mapping.map(internal);
                byte[] result = remapClass(data, mapping);
                write(out, renamed + ".class", result);
                classes++;
            }
        }
        System.out.println("remapped classes=" + classes + " resources=" + copied);
    }

    private static byte[] remapClass(byte[] data, Remapper mapping) throws IOException {
        ClassReader reader = new ClassReader(data);
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassRemapper(writer, mapping), 0);
        return writer.toByteArray();
    }

    private static void write(ZipOutputStream out, String name, byte[] data) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        out.putNextEntry(entry);
        out.write(data);
        out.closeEntry();
    }

    private static byte[] readAll(InputStream in, byte[] buffer) throws IOException {
        ArrayList<byte[]> chunks = new ArrayList<>();
        int total = 0;
        int read;
        while ((read = in.read(buffer)) > 0) {
            chunks.add(java.util.Arrays.copyOf(buffer, read));
            total += read;
        }
        byte[] all = new byte[total];
        int offset = 0;
        for (byte[] chunk : chunks) {
            System.arraycopy(chunk, 0, all, offset, chunk.length);
            offset += chunk.length;
        }
        return all;
    }

    private static final class Mapping extends Remapper {
        @Override
        public String map(String internalName) {
            String official = CLASSES.get(internalName);
            return official != null ? official : internalName;
        }

        @Override
        public String mapMethodName(String owner, String name, String descriptor) {
            if (owner == null) {
                return name;
            }
            String srg = METHODS.get(owner + "." + name + descriptor);
            return srg != null ? srg : name;
        }

        @Override
        public String mapFieldName(String owner, String name, String descriptor) {
            String srg = FIELDS.get(owner + "." + name);
            if (srg == null && owner != null) {
                // поля внутренних классов иногда адресуются через внешний класс
                srg = FIELDS.get(owner + "." + name);
            }
            return srg != null ? srg : name;
        }

        @Override
        public String mapRecordComponentName(String owner, String name, String descriptor) {
            return mapFieldName(owner, name, descriptor);
        }
    }
}
