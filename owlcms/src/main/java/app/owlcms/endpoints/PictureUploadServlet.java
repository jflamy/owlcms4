package app.owlcms.endpoints;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.slf4j.LoggerFactory;

import app.owlcms.access.Permission;
import app.owlcms.access.PinModeAuthenticator;
import app.owlcms.access.ServletTokenGuard;
import app.owlcms.audit.AuditActor;
import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.AthleteRepository;
import app.owlcms.data.config.Config;
import app.owlcms.data.records.PersonalRecords;
import app.owlcms.i18n.Translator;
import app.owlcms.utils.ProxyUtils;
import app.owlcms.utils.ResourceWalker;
import app.owlcms.utils.URLUtils;
import ch.qos.logback.classic.Logger;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import tools.jackson.databind.ObjectMapper;

@WebServlet(urlPatterns = {
        PictureUploadServlet.PATH,
        PictureUploadServlet.ACCESS_PATH,
        PictureUploadServlet.ATHLETES_PATH,
        PictureUploadServlet.UPLOAD_PATH
})
@MultipartConfig(fileSizeThreshold = 1024 * 1024, maxFileSize = 5L * 1024 * 1024,
        maxRequestSize = 6L * 1024 * 1024)
@SuppressWarnings("serial")
public class PictureUploadServlet extends HttpServlet {

    public static final String PATH = "/pictures";
    public static final String ACCESS_PATH = "/pictures/access";
    public static final String ATHLETES_PATH = "/pictures/athletes";
    public static final String UPLOAD_PATH = "/pictures/upload";

    private static final Logger logger = (Logger) LoggerFactory.getLogger(PictureUploadServlet.class);
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        String path = request.getServletPath();
        if (ACCESS_PATH.equals(path)) {
            serveAccessRequirements(request, response);
            return;
        }
        if (ATHLETES_PATH.equals(path)) {
            serveAthletes(request, response);
            return;
        }

        if (!PATH.equals(path)) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

        try (InputStream page = getServletContext().getResourceAsStream("/pictures/index.html")) {
            if (page == null) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            response.setStatus(HttpServletResponse.SC_OK);
            response.setContentType("text/html;charset=UTF-8");
            response.setHeader("Cache-Control", "no-cache");
            page.transferTo(response.getOutputStream());
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (!UPLOAD_PATH.equals(request.getServletPath())) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

        AuditActor actor = authorize(request, response, "athlete picture upload");
        if (actor == null) {
            return;
        }

        String athleteIdText = request.getParameter("athleteId");
        String membership = request.getParameter("membership");
        if (athleteIdText == null || athleteIdText.isBlank()) {
            jsonError(response, HttpServletResponse.SC_BAD_REQUEST, "athleteId is required");
            return;
        }

        final long athleteId;
        try {
            athleteId = Long.parseLong(athleteIdText);
        } catch (NumberFormatException e) {
            jsonError(response, HttpServletResponse.SC_BAD_REQUEST, "athleteId is invalid");
            return;
        }

        Athlete athlete = AthleteRepository.findById(athleteId);
        if (athlete == null) {
            jsonError(response, HttpServletResponse.SC_NOT_FOUND, "athlete not found");
            return;
        }
        String pictureKey = PersonalRecords.identityFor(athlete);
        if (membership != null && !membership.isBlank() && !membership.equals(pictureKey)) {
            jsonError(response, HttpServletResponse.SC_CONFLICT, "athlete membership changed");
            return;
        }

        String targetMembership = athlete.getMembership();
        if (targetMembership == null || targetMembership.isBlank()) {
            targetMembership = pictureKey;
            athlete.setMembership(targetMembership);
            AthleteRepository.save(athlete);
        } else if (targetMembership.startsWith("GEN:")) {
            targetMembership = pictureKey;
            athlete.setMembership(targetMembership);
            AthleteRepository.save(athlete);
        }

        Part image;
        try {
            image = request.getPart("image");
        } catch (IllegalStateException e) {
            jsonError(response, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "image is too large");
            return;
        }
        if (image == null || image.getSize() <= 0) {
            jsonError(response, HttpServletResponse.SC_BAD_REQUEST, "image is required");
            return;
        }

        BufferedImage source;
        try (InputStream input = image.getInputStream()) {
            source = ImageIO.read(input);
        }
        if (source == null) {
            jsonError(response, HttpServletResponse.SC_BAD_REQUEST, "image is not a supported image");
            return;
        }
        if (source.getWidth() > 2160 || source.getHeight() > 2160) {
            jsonError(response, HttpServletResponse.SC_BAD_REQUEST, "image dimensions exceed 2160 pixels");
            return;
        }

        BufferedImage normalized = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = normalized.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(source, 0, 0, null);
        } finally {
            graphics.dispose();
        }

        Path pictures = getPicturesDirectory();
        Files.createDirectories(pictures);
        String safeName = URLUtils.sanitizeFilename(targetMembership);
        Path target = pictures.resolve(safeName + ".jpg");
        Path temporary = Files.createTempFile(pictures, "upload-", ".jpg");
        try (OutputStream out = Files.newOutputStream(temporary)) {
            if (!ImageIO.write(normalized, "jpeg", out)) {
                throw new IOException("JPEG encoder unavailable");
            }
        }

        try {
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        }

        Map<String, Object> responseBody = new HashMap<>();
        responseBody.put("uploadId", request.getParameter("uploadId"));
        responseBody.put("membership", targetMembership);
        responseBody.put("path", "pictures/" + safeName + ".jpg");
        responseBody.put("modifiedAt", Files.getLastModifiedTime(target).toMillis());
        response.setStatus(HttpServletResponse.SC_OK);
        writeJson(response, responseBody);
        logger.info("{} stored picture for athlete id={} membership={}",
                actor == null ? "unknown" : actor, athleteId, targetMembership);
    }

    private void serveAthletes(HttpServletRequest request, HttpServletResponse response) throws IOException {
        AuditActor actor = authorize(request, response, "athlete picture roster");
        if (actor == null) {
            return;
        }

        List<Map<String, Object>> athletes = AthleteRepository.findAll().stream()
                .map(a -> {
                    Map<String, Object> row = new HashMap<>();
                    row.put("id", a.getId() != null ? String.valueOf(a.getId()) : null);
                    row.put("membership", a.getMembership());
                    row.put("pictureKey", PersonalRecords.identityFor(a));
                    row.put("name", a.getFullName());
                    row.put("lastName", a.getLastName());
                    row.put("firstName", a.getFirstName());
                    row.put("team", a.getTeam());
                    row.put("startNumber", a.getStartNumber());
                    return row;
                })
                .toList();

        Map<String, Object> body = new HashMap<>();
        body.put("athletes", athletes);
        body.put("loadedAt", System.currentTimeMillis());
        writeJson(response, body);
    }

    private AuditActor authorize(HttpServletRequest request, HttpServletResponse response, String what) {
        String host = ProxyUtils.getClientIp(request);
        return ServletTokenGuard.authorize(request, response, host, Permission.METADATA_EDITING, what);
    }

    private void serveAccessRequirements(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Map<String, Object> body = new HashMap<>();
        boolean accountsMode = Config.getCurrent().isAccountsMode();
        body.put("requiresCredential", accountsMode || PinModeAuthenticator.officialsPinExpected());
        body.put("credentialType", accountsMode ? "token" : "pin");
        body.put("loginLabel", Translator.translate("Log_In", request.getLocale()));
        body.put("credentialLabel", Translator.translate(accountsMode ? "Access.Token.Title" : "EnterPin",
                request.getLocale()));
        body.put("loginDenied", Translator.translate("LoginDenied", request.getLocale()));
        writeJson(response, body);
    }

    private Path getPicturesDirectory() {
        Path local = ResourceWalker.getLocalDirPath();
        return local != null ? local.resolve("pictures") : Path.of("local", "pictures");
    }

    private void jsonError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        Map<String, Object> body = new HashMap<>();
        body.put("error", message);
        writeJson(response, body);
    }

    private void writeJson(HttpServletResponse response, Map<String, Object> body) throws IOException {
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json;charset=UTF-8");
        JSON_MAPPER.writeValue(response.getOutputStream(), body);
    }
}
