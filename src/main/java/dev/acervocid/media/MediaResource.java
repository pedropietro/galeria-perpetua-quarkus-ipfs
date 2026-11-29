package dev.acervocid.media;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import dev.acervocid.ApiException;
import io.quarkiverse.ipfs.runtime.DagService;
import io.smallrye.common.annotation.Blocking;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.StreamingOutput;

@Path("/api/media")
@Blocking
@Produces(MediaType.APPLICATION_JSON)
public class MediaResource {

    @Inject
    AcervoService acervo;

    @Inject
    DagService dag;

    @GET
    public List<MediaView> list() {
        return acervo.list();
    }

    @POST
    @Path("/preview")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    public PreviewResult preview(@RestForm("file") FileUpload file) {
        byte[] bytes = read(file);
        return acervo.preview(file.fileName(), bytes);
    }

    @POST
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    public Response create(@RestForm("file") FileUpload file, @RestForm("name") String name) {
        byte[] bytes = read(file);
        IngestResult result = acervo.ingest(name, file.fileName(), file.contentType(), bytes);
        return Response.status(result.duplicate() ? 200 : 201).entity(result).build();
    }

    @GET
    @Path("/{cid}")
    public MediaView get(@PathParam("cid") String cid) {
        return acervo.get(cid);
    }

    @GET
    @Path("/{cid}/content")
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    public Response content(@PathParam("cid") String cid) {
        MediaItem item = acervo.requireItem(cid);
        byte[] body = acervo.original(item.cid);
        return Response.ok(body, item.contentType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition(item.name))
                .build();
    }

    @GET
    @Path("/{cid}/ipfs")
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    public Response ipfs(@PathParam("cid") String cid) {
        MediaItem item = acervo.requireItem(cid);
        StreamingOutput body = output -> dag.writeFile(item.cid, output).join();
        return Response.ok(body, item.contentType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition(item.name))
                .build();
    }

    @GET
    @Path("/{cid}/thumbnail")
    @Produces("image/jpeg")
    public byte[] thumbnail(@PathParam("cid") String cid) {
        return acervo.thumbnail(cid);
    }

    @POST
    @Path("/{cid}/verify")
    public VerifyReport verify(@PathParam("cid") String cid) {
        return acervo.verify(cid);
    }

    @POST
    @Path("/{cid}/pin")
    public MediaView pin(@PathParam("cid") String cid) {
        return acervo.retryPin(cid);
    }

    private static byte[] read(FileUpload file) {
        if (file == null || file.filePath() == null) {
            throw new ApiException(400, "Falta o arquivo.");
        }
        try {
            return Files.readAllBytes(file.filePath());
        } catch (IOException failure) {
            throw new ApiException(400, "Não foi possível ler o upload.");
        }
    }

    private static String disposition(String name) {
        String ascii = name == null ? "arquivo" : name.replaceAll("[^\\p{Alnum}. _-]", "_");
        if (ascii.isBlank()) {
            ascii = "arquivo";
        }
        return "inline; filename=\"" + ascii + "\"";
    }
}
