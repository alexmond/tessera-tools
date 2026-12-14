package org.alexmond.tesseratools.geojson.cli;

import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Spring Boot executable for the GeoJSON validator. The library it calls has no Spring.
 */
@SpringBootApplication
public class GeoJsonApplication {

	public static void main(String[] args) {
		SpringApplication application = new SpringApplication(GeoJsonApplication.class);
		application.setBannerMode(Banner.Mode.OFF);
		application.setLogStartupInfo(false);
		int code;
		try (ConfigurableApplicationContext context = application.run(args)) {
			code = context.getBean(GeoJsonApplication.class).run(args);
		}
		System.exit(code);
	}

	int run(String[] args) {
		return new GeoJsonCommand().run(args, System.out, System.err);
	}

}
