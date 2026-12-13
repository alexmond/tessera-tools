package org.alexmond.tesseratools.spring;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds {@code tessera.tools.*} properties.
 */
@ConfigurationProperties(prefix = "tessera.tools")
public class TesseraToolsProperties {

	/**
	 * When true, {@link Cjval#accepts} rejects a report that has warnings.
	 */
	private boolean failOnWarning;

	public boolean isFailOnWarning() {
		return this.failOnWarning;
	}

	public void setFailOnWarning(boolean failOnWarning) {
		this.failOnWarning = failOnWarning;
	}

}
