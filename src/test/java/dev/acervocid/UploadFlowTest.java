package dev.acervocid;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;

@QuarkusTest
class UploadFlowTest {

    @Test
    void uploadDedupVerifyAndThumbnail() throws Exception {
        byte[] note = "Nota de campo — os bytes são a identidade.".getBytes(StandardCharsets.UTF_8);

        Response firstPreview = preview(note);
        assertEquals(200, firstPreview.statusCode(), firstPreview.asString());
        String cid = firstPreview.jsonPath().getString("cid");
        assertEquals(cid, preview(note).jsonPath().getString("cid"));
        assertEquals(false, firstPreview.jsonPath().getBoolean("alreadyInAcervo"));
        assertEquals("raw", firstPreview.jsonPath().getString("codec"));

        Response created = upload("nota.txt", "Nota de campo", "text/plain", note);
        assertEquals(201, created.statusCode(), created.asString());
        assertEquals(false, created.jsonPath().getBoolean("duplicate"));
        assertEquals(cid, created.jsonPath().getString("item.cid"));
        assertEquals("Nota de campo", created.jsonPath().getString("item.name"));
        assertEquals("originals/" + cid, created.jsonPath().getString("item.s3OriginalKey"));
        assertEquals("thumbs/" + cid + ".jpg", created.jsonPath().getString("item.s3ThumbKey"));
        assertEquals(note.length, created.jsonPath().getInt("item.sizeBytes"));
        assertEquals(sha256(note), created.jsonPath().getString("item.sha256"));
        assertEquals("PINNED", created.jsonPath().getString("item.pinStatus"));
        assertEquals(true, created.jsonPath().getBoolean("item.cidMatchesKubo"));
        assertEquals(true, created.jsonPath().getBoolean("item.blockPresent"));

        Response duplicate = upload("outra.txt", "Outro nome", "text/plain", note);
        assertEquals(200, duplicate.statusCode(), duplicate.asString());
        assertEquals(true, duplicate.jsonPath().getBoolean("duplicate"));
        assertEquals(cid, duplicate.jsonPath().getString("item.cid"));
        assertEquals("Nota de campo", duplicate.jsonPath().getString("item.name"));

        byte[] shifted = note.clone();
        shifted[shifted.length - 1] = (byte) (shifted[shifted.length - 1] ^ 0x5a);
        Response other = upload("nota.txt", "Nota alterada", "text/plain", shifted);
        assertEquals(201, other.statusCode(), other.asString());
        assertNotEquals(cid, other.jsonPath().getString("item.cid"));

        Response listed = given().get("/api/media");
        assertEquals(200, listed.statusCode(), listed.asString());
        assertTrue(listed.asString().contains(cid));

        Response detail = given().get("/api/media/{cid}", cid);
        assertEquals(200, detail.statusCode(), detail.asString());
        assertEquals(cid, detail.jsonPath().getString("cid"));

        byte[] content = given().get("/api/media/{cid}/content", cid).then().statusCode(200).extract().asByteArray();
        assertArrayEquals(note, content);
        byte[] viaIpfs = given().get("/api/media/{cid}/ipfs", cid).then().statusCode(200).extract().asByteArray();
        assertArrayEquals(note, viaIpfs);

        byte[] thumb = given().get("/api/media/{cid}/thumbnail", cid).then().statusCode(200).extract().asByteArray();
        assertTrue(thumb.length > 16);
        assertEquals((byte) 0xff, thumb[0]);
        assertEquals((byte) 0xd8, thumb[1]);

        Response verified = given().post("/api/media/{cid}/verify", cid);
        assertEquals(200, verified.statusCode(), verified.asString());
        assertEquals(true, verified.jsonPath().getBoolean("intact"));
        assertEquals(true, verified.jsonPath().getBoolean("blockPresent"));
        assertEquals(true, verified.jsonPath().getBoolean("rawBlockMatchesPayload"));
        assertEquals(true, verified.jsonPath().getBoolean("ipfsBytesMatchStoredHash"));
        assertEquals(true, verified.jsonPath().getBoolean("s3BytesMatchStoredHash"));
        assertEquals(true, verified.jsonPath().getBoolean("recomputedCidMatches"));
        assertEquals(cid, verified.jsonPath().getString("recomputedCid"));

        Response again = preview(note);
        assertEquals(true, again.jsonPath().getBoolean("alreadyInAcervo"));
        assertEquals("Nota de campo", again.jsonPath().getString("existingName"));

        byte[] png = pngBytes();
        Response image = upload("amostra.png", "Amostra", "image/png", png);
        assertEquals(201, image.statusCode(), image.asString());
        String imageCid = image.jsonPath().getString("item.cid");
        assertFalse(imageCid.equals(cid));
        byte[] imageThumb = given().get("/api/media/{cid}/thumbnail", imageCid).then().statusCode(200).extract().asByteArray();
        assertEquals((byte) 0xff, imageThumb[0]);
        assertEquals((byte) 0xd8, imageThumb[1]);
    }

    private static Response preview(byte[] bytes) {
        return given()
                .multiPart("file", "nota.txt", bytes, "text/plain")
                .post("/api/media/preview");
    }

    private static Response upload(String filename, String name, String type, byte[] bytes) {
        return given()
                .multiPart("file", filename, bytes, type)
                .multiPart("name", name)
                .post("/api/media");
    }

    private static String sha256(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private static byte[] pngBytes() throws Exception {
        BufferedImage image = new BufferedImage(24, 24, BufferedImage.TYPE_INT_RGB);
        Graphics2D pen = image.createGraphics();
        pen.setColor(new Color(0x1F, 0x6B, 0x4A));
        pen.fillRect(0, 0, 24, 24);
        pen.dispose();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", output));
        return output.toByteArray();
    }
}
