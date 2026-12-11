package com.plagiarismchecker.service.wiki;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Command-line import, e.g.
 * <pre>java -jar backend.jar --import-wikipedia=/data/enwiki-latest-pages-articles.xml.bz2 --import-limit=10000</pre>
 * Options: {@code --import-limit=N} (default: all), {@code --import-embeddings=true} (default false).
 * The application exits when the import is done.
 */
@Component
public class WikipediaImportRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(WikipediaImportRunner.class);

    private final WikipediaImportService importer;
    private final ConfigurableApplicationContext context;

    public WikipediaImportRunner(WikipediaImportService importer, ConfigurableApplicationContext context) {
        this.importer = importer;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (!args.containsOption("import-wikipedia")) {
            return;
        }
        Path dump = Path.of(args.getOptionValues("import-wikipedia").get(0));
        long limit = args.containsOption("import-limit") ? Long.parseLong(args.getOptionValues("import-limit").get(0)) : 0;
        boolean embeddings = args.containsOption("import-embeddings")
                && Boolean.parseBoolean(args.getOptionValues("import-embeddings").get(0));
        int code = 0;
        if (!Files.isReadable(dump)) {
            log.error("Cannot read {}", dump);
            code = 1;
        } else {
            WikipediaImportService.ImportResult r = importer.importDump(dump, limit, embeddings);
            System.out.printf("Wikipedia import: %d articles read, %d imported, %d skipped%n", r.read(), r.imported(),
                    r.skipped());
        }
        int exit = code;
        System.exit(SpringApplication.exit(context, () -> exit));
    }
}
