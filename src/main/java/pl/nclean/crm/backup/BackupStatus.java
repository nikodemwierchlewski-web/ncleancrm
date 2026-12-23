package pl.nclean.crm.backup;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import pl.nclean.crm.shared.BusinessDates;

/** How fresh the copies made on the owner's computer are. Reads the file names in one folder, never the copies. */
@Service
public class BackupStatus {
    // Names given by docker/pc/database.sh, in Polish time. The checksum appears last, after the copy was verified.
    private static final Pattern NAME=Pattern.compile("(?:auto|nclean)-(\\d{8}-\\d{6})-\\w+\\.dump");
    private static final DateTimeFormatter STAMP=DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private final Path folder;
    private final LocalDateTime started=LocalDateTime.now(BusinessDates.WARSAW);

    public BackupStatus(@Value("${crm.backup.directory:}") String folder){
        this.folder=folder.isBlank()?null:Path.of(folder);
    }

    /** Late: over three days old. In the first hour after the computer starts the new copy is still on its way. */
    public record Status(LocalDateTime newest,boolean late){}

    /** Null where copies are made another way, for example on a server. */
    public Status current(){
        return folder==null?null:at(LocalDateTime.now(BusinessDates.WARSAW));
    }

    Status at(LocalDateTime now){
        var newest=newest();
        boolean old=newest==null||newest.isBefore(now.minusDays(3));
        return new Status(newest,old&&started.isBefore(now.minusHours(1)));
    }

    private LocalDateTime newest(){
        try(var files=Files.list(folder)){
            var names=files.map(file->file.getFileName().toString()).collect(Collectors.toSet());
            return names.stream().filter(name->names.contains(name+".sha256"))
                .map(NAME::matcher).filter(Matcher::matches).map(name->LocalDateTime.parse(name.group(1),STAMP))
                .max(Comparator.naturalOrder()).orElse(null);
        }catch(IOException|UncheckedIOException unreadable){
            return null;
        }
    }
}
