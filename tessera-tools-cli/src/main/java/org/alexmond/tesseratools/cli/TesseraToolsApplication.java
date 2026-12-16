package org.alexmond.tesseratools.cli;

import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Spring Boot executable that runs every check on a Tessera model. The library it calls
 * has no Spring.
 * <p>
 * Start-up is kept short: the tool needs no auto-configuration and no logging system, so
 * neither is loaded (the core calls this command from its gate, once per run).
 */
@SpringBootConfiguration(proxyBeanMethods = false)
public class TesseraToolsApplication {

	public static void main(String[] args) {
		System.setProperty("org.springframework.boot.logging.LoggingSystem", "none");
		SpringApplication application = new SpringApplication(TesseraToolsApplication.class);
		application.setBannerMode(Banner.Mode.OFF);
		application.setLogStartupInfo(false);
		application.setLazyInitialization(true);
		int code;
		try (ConfigurableApplicationContext context = application.run(args)) {
			code = context.getBean(TesseraToolsApplication.class).run(args);
		}
		System.exit(code);
	}

	int run(String[] args) {
		return new ValidateCommand().run(args, System.out, System.err);
	}

}
