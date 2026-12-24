package pl.nclean.crm.backup;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import pl.nclean.crm.shared.BusinessDates;

/**
 * How fresh the copies are. On the owner's computer it reads the file names in one folder, on a server the time
 * of the marks left by the nightly copies (deploy/ops/nightly.py). It never opens a copy.
 */
@Service
public class BackupStatus {
    // Names given by docker/pc/database.sh, in Polish time. The checksum appears last, after the copy was verified.
    private static final Pattern NAME=Pattern.compile("(?:auto|nclean)-(\\d{8}-\\d{6})-\\w+\\.dump");
    private static final DateTimeFormatter STAMP=DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private final Path folder;
    private final List<Path> marks;
    private final LocalDateTime started=LocalDateTime.now(BusinessDates.WARSAW);

    public BackupStatus(@Value("${crm.backup.directory:}") String folder,@Value("${crm.backup.marks:}") List<String> marks){
        this.folder=folder.isBlank()?null:Path.of(folder);
        this.marks=marks.stream().map(Path::of).toList();
    }

    /** Late: over three days old. In the first hour after the computer starts the new copy is still on its way. */
    public record Status(LocalDateTime newest,boolean late,boolean server){}

    /** Null where copies are made another way. */
    public Status current(){
        return folder==null&&marks.isEmpty()?null:at(LocalDateTime.now(BusinessDates.WARSAW));
    }

    Status at(LocalDateTime now){
        boolean server=folder==null;
        var newest=server?oldestMark():newest();
        boolean old=newest==null||newest.isBefore(now.minusDays(3));
        return new Status(newest,old&&started.isBefore(now.minusHours(1)),server);
    }

    /** The CRM and the website have separate copies; the owner is as safe as the older one. A missing mark means no copy at all. */
    private LocalDateTime oldestMark(){
        LocalDateTime oldest=null;
        for(var mark:marks){
            try{
                var made=LocalDateTime.ofInstant(Files.getLastModifiedTime(mark).toInstant(),BusinessDates.WARSAW);
                if(oldest==null||made.isBefore(oldest)) oldest=made;
            }catch(IOException missing){
                return null;
            }
        }
        return oldest;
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
