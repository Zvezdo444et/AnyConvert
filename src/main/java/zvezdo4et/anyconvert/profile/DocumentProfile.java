package zvezdo4et.anyconvert.profile;

import zvezdo4et.anyconvert.core.ConversionProfile;
import zvezdo4et.anyconvert.core.FileConverter;
import zvezdo4et.anyconvert.docs.DocumentConverter;

import java.util.List;

public final class DocumentProfile implements ConversionProfile {

    private final DocumentConverter converter = new DocumentConverter();

    @Override public String title() { return "📄 Документы"; }
    @Override public List<String> sourceFormats() { return DocumentConverter.allSourceFormats(); }
    @Override public List<String> targetFormatsFor(String srcExt) { return DocumentConverter.targetsFor(srcExt); }
    @Override public String defaultTarget() { return "PDF"; }
    @Override public FileConverter converter() { return converter; }
}
