package africa.jopen.wayfar.profile;

public class SftpPrefs {
    public String defaultLocalDir = System.getProperty("user.home");
    public String defaultRemoteDir = "";
    public String editorCommand = "";
    public boolean restoreLastFolders = true;
    public OverwritePolicy overwritePolicy = OverwritePolicy.ASK;
    public TransferMode transferMode = TransferMode.BINARY;
    public int parallelTransfers = 2;
    public boolean verifyChecksums = false;
    public boolean preserveTimes = true;
    public int bandwidthLimitKbps = 0;
    public String excludePatterns = ".git, node_modules, .DS_Store";
    public boolean showHiddenFiles = false;

    public SftpPrefs copy() {
        SftpPrefs p = new SftpPrefs();
        p.defaultLocalDir = defaultLocalDir;
        p.defaultRemoteDir = defaultRemoteDir;
        p.editorCommand = editorCommand;
        p.restoreLastFolders = restoreLastFolders;
        p.overwritePolicy = overwritePolicy;
        p.transferMode = transferMode;
        p.parallelTransfers = parallelTransfers;
        p.verifyChecksums = verifyChecksums;
        p.preserveTimes = preserveTimes;
        p.bandwidthLimitKbps = bandwidthLimitKbps;
        p.excludePatterns = excludePatterns;
        p.showHiddenFiles = showHiddenFiles;
        return p;
    }
}
