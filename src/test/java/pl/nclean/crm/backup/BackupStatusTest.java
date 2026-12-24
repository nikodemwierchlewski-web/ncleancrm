package pl.nclean.crm.backup;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.nclean.crm.shared.BusinessDates;
import static org.assertj.core.api.Assertions.assertThat;

class BackupStatusTest {
    @TempDir Path folder;

    private static BackupStatus computer(Path folder){
        return new BackupStatus(folder.toString(),List.of());
    }

    private void copy(String name) throws Exception {
        Files.createFile(folder.resolve(name));
        Files.createFile(folder.resolve(name+".sha256"));
    }

    @Test void newestVerifiedCopyCountsWhoeverMadeIt() throws Exception {
        copy("auto-20260301-070500-aB3dE6.dump");
        copy("nclean-20260302-180000-aB3dE6.dump");
        copy("stara-baza.dump");
        Files.createFile(folder.resolve("auto-20260304-070500-aB3dE6.dump"));
        Files.createFile(folder.resolve("auto-20260305-070500-aB3dE6.partial"));
        Files.createFile(folder.resolve("auto-20260306-070500-aB3dE6.dump.sha256"));
        assertThat(computer(folder).current().newest()).isEqualTo(LocalDateTime.of(2026,3,2,18,0));
    }

    @Test void warnsAfterThreeDaysButNotRightAfterStart() throws Exception {
        var status=computer(folder);
        var now=LocalDateTime.now(BusinessDates.WARSAW);
        assertThat(status.at(now)).isEqualTo(new BackupStatus.Status(null,false,false));
        assertThat(status.at(now.plusHours(2)).late()).isTrue();
        copy("auto-"+now.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))+"-aB3dE6.dump");
        assertThat(status.at(now.plusHours(71)).late()).isFalse();
        assertThat(status.at(now.plusHours(73)).late()).isTrue();
    }

    @Test void saysNothingWithoutAFolderAndSurvivesAMissingOne() {
        assertThat(new BackupStatus("",List.of()).current()).isNull();
        assertThat(computer(folder.resolve("brak")).current().newest()).isNull();
    }

    @Test void onAServerTheOlderOfBothNightlyCopiesCounts() throws Exception {
        var crm=Files.createFile(folder.resolve("crm"));
        var site=folder.resolve("cms");
        var status=new BackupStatus("",List.of(crm.toString(),site.toString()));
        var now=LocalDateTime.now(BusinessDates.WARSAW);
        assertThat(status.at(now.plusHours(2))).isEqualTo(new BackupStatus.Status(null,true,true));
        Files.createFile(site);
        assertThat(status.at(now.plusHours(2)).late()).isFalse();
        var old=LocalDateTime.of(2026,7,3,3,31);
        Files.setLastModifiedTime(site,FileTime.from(old.atZone(BusinessDates.WARSAW).toInstant()));
        assertThat(status.at(now.plusHours(2))).isEqualTo(new BackupStatus.Status(old,true,true));
    }
}
