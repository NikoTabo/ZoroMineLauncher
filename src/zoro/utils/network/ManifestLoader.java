package zoro.utils.network;

import com.google.gson.Gson;
import zoro.client.Manifest;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class ManifestLoader {
    public static Manifest getManifest(DataInputStream dis) throws IOException {
        // Получаем манифест
        int lenght = dis.readInt();

        byte[] manifestBytes = new byte[lenght];
        dis.readFully(manifestBytes);

        String manifestJson = new String(manifestBytes, StandardCharsets.UTF_8);

        Gson gson = new Gson();
        return gson.fromJson(manifestJson, Manifest.class);
    }
}
