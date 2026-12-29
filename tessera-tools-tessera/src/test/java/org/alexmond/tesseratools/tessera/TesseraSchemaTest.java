package org.alexmond.tesseratools.tessera;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

import org.alexmond.tesseratools.cjval.json.Jsons;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TesseraSchemaTest {

	@Test
	void carriesTheFilesOfRelease030() {
		TesseraSchema schema = new TesseraSchema();
		assertThat(schema.release()).isEqualTo("0.3.0");
		assertThat(schema.extensionName()).isEqualTo("tessera");
		assertThat(schema.published()).isTrue();
	}

	/**
	 * The pin the Tessera core sent for format 0.3.0 (core commit b10870ce). A new pin
	 * changes these values and nothing else.
	 */
	@Test
	void theFilesAreThePinnedFiles() throws NoSuchAlgorithmException {
		TesseraSchema schema = new TesseraSchema();
		assertThat(sha256(schema.extension()))
			.isEqualTo("29a52019cf8465086a1f9fcae0a49cadce89dc6d16dd564efb1f6bc117b3a1ee");
		assertThat(sha256(schema.cityJsonSchema()))
			.isEqualTo("61131fd3421e515238f5e994de4cc33e82d5dd13ed4e8a0161f5423a3ab3782c");
		assertThat(sha256(schema.geoJsonSchema()))
			.isEqualTo("d53965d3885db178bc579e82744f6bb754fee94d391c60f78185225271d18652");
	}

	/**
	 * {@code format.json} (stamp, twin kinds, CityJSON's own attribute names, the tree
	 * kinds and decimals) is the core's {@code write_format_json} output at the same
	 * commit, byte for byte.
	 */
	@Test
	void theFormatFactsAreTheGeneratedFile() throws NoSuchAlgorithmException {
		assertThat(sha256(TesseraSchema.read(TesseraSchema.FORMAT)))
			.isEqualTo("245f38c663e6e81720d192f93f41164748963b38f8390e5c678692fcd9f7748b");
	}

	/**
	 * The files of formats 0.4.0 (as published in tessera-formats, commit 701da0e) and
	 * 0.5.0 (core commit 2b966364), and of 0.6.0 (core branch s060), byte for byte.
	 */
	@ParameterizedTest
	@ValueSource(strings = { "0.4.0/format.json 540e5a993ac0c79ecdbc2c036d7d41652447badfad986f2561bb7de603291a12",
			"0.4.0/rules.json a217e3848c75d95cb872507613559c3d22f60bda4a2ad8b0282ac0bf778ec09b",
			"0.4.0/tessera-evidence.ext.json eac50df52aa19c050316fc0b6bbbcd092825059da8efc0c39c2dacf04d5f3aa1",
			"0.4.0/tessera-model.cityjson.schema.json c0e91fe545fd9232bd6f606f3fac97e9aeb75e8c8410353488b81c4cfc90a447",
			"0.4.0/tessera-model.geojson.schema.json aeccaae31cf189780b5777ee806c8e5220e9d0feb540f285e2e89f27fc7488d9",
			"0.4.0/tessera-stadium.ext.json 850b4b072debc7222adb1450550644799d429577a40c7558341b1b9b8c0c2052",
			"0.4.0/tessera-stoa.ext.json 3c1417207fef7e0e6eb7a48195ae1f13fbf75b4468d93dc53b05a05ff511d60c",
			"0.4.0/tessera-temples.ext.json e0f9217cde0f35ca027adb0de08294bd219b714760f15cbcbfd923ca52587c7e",
			"0.4.0/tessera-temporal.ext.json 824ec389f779e19318e8fa012d0cc39440842deac5e6b334750381818861fc01",
			"0.4.0/tessera-theatre.ext.json acf7ffdef8d10f38f29bd59c014a15d2e7f91fdb3a2169f6a9205cf26534cc7d",
			"0.4.0/tessera.ext.json 1f49f7eb7aae2eb27172b0bb299bdaadbfb40f457f9b16a5546b08932a3fc479",
			"0.5.0/format.json 7b95a8d339b287d9e1563abdcad4d6bbefca654c26ba717130f0bd544cac9c7b",
			"0.5.0/rules.json 87b34382e2573f2bfd27df19f49505f4f491a82bee3d6dea58961a55c5e0e4ee",
			"0.5.0/tessera-evidence.ext.json f4c6fe12c220881a15c7e9a27322e1d8c1d2f2c7961abb62fad83627917f2916",
			"0.5.0/tessera-model.cityjson.schema.json b542a898611e7c3e3cbd84e9d13e2c3dd55a0689d4e24d7497f52e09eb6af373",
			"0.5.0/tessera-model.geojson.schema.json 9679a09cb155b107c0d2385646f3d0c19d769417c1e0dbcf0cf87461b8d1fa8c",
			"0.5.0/tessera-stadium.ext.json d40ea097d9461493e1cd983151f2e1b84e84ef7e9cdeed1d4ab641ce388a0414",
			"0.5.0/tessera-stoa.ext.json a21b1cc97b7c42071caad565afaea140dc96765c263df8e33a385386727d59e9",
			"0.5.0/tessera-temples.ext.json 58cfeee4f7ce111761d5ba1f3b36a629142801c6100a6b3d82666ee419ce18d3",
			"0.5.0/tessera-temporal.ext.json 1be40d7c2522db846f7464e068328724044cea396eb9187d731897ceca4f3207",
			"0.5.0/tessera-theatre.ext.json 6ad79e4502da71825b75b40c052b371c50e4ebd55ecf07fb023959c8459107be",
			"0.5.0/tessera.ext.json b5fadf91f438bd84cd1fdba7903a0b501b1f4807bf19430ac604187106ccc865",
			"0.6.0/format.json ccbb252e7d53adc7f30d3dfb355d65af76551ffb86cde2215213e437e8c4bc3e",
			"0.6.0/rules.json 83cb0ad233e66d2067f71a565f156831e16e200e03a00e73b8205dd59f251c7d",
			"0.6.0/tessera-evidence.ext.json eb622a8852963c1e3538199f2c8d91ae8af4a9266b4b3a7b01729dadc2acbd30",
			"0.6.0/tessera-model.cityjson.schema.json b24d811590408f491c4309278633df5641c10bab8a55dfaedf9e91327f55972d",
			"0.6.0/tessera-model.geojson.schema.json 8b8616c89b4946f8f98505933480b2d2e4486411016b71f23d791e084cac41f2",
			"0.6.0/tessera-stadium.ext.json 44c38dff5acc0a67356209c0892b2097d89ed76a6807aec40a7fbcba79da65ef",
			"0.6.0/tessera-stoa.ext.json 94935000018f5bd8e38d782550e267531b7f382683794beb6fca2202cbd4f982",
			"0.6.0/tessera-temples.ext.json 504d93d5fb45e0d31c728b961007f7ff1ecdb969e0fb92d0d2e488f25e579cbd",
			"0.6.0/tessera-temporal.ext.json 077c31997180fce694caf3a126af29977770c9bef3617cafdf6b1e50829d723c",
			"0.6.0/tessera-theatre.ext.json 3216f00f266859981f8f6a05b862927c501a1ddfacccb23832df7d78b54e82d1",
			"0.6.0/tessera.ext.json da7f11f5711a27a2ae94601bc18e25ef1e16a8c33e0f1702fb758004b4ea7398" })
	void theLaterFormatsAreThePinnedFiles(String pin) throws NoSuchAlgorithmException {
		String[] fileAndSum = pin.split(" ");
		assertThat(sha256(TesseraSchema.read(fileAndSum[0]))).isEqualTo(fileAndSum[1]);
	}

	@Test
	void theStampNamesTheFormat() throws IOException {
		for (String release : TesseraSchema.RELEASES) {
			assertThat(TesseraSchema.releaseOf(stamped(release))).isEqualTo(release);
			assertThat(TesseraValidator.forFile(stamped(release)).stamp().path("version").asString())
				.isEqualTo(release);
		}
		assertThat(TesseraSchema.releaseOf(Jsons.mapper().createObjectNode())).as("no stamp").isEqualTo("0.3.0");
		ObjectNode retired = Jsons.mapper().createObjectNode();
		retired.putObject("+tessera_format").put("name", "tessera").put("version", "0.2.0");
		for (ObjectNode unknown : List.of(stamped("0.7.0"), retired)) {
			assertThatThrownBy(() -> TesseraSchema.releaseOf(unknown)).isInstanceOf(IOException.class)
				.hasMessageContaining("0.3.0, 0.4.0, 0.5.0, 0.6.0");
		}
		assertThatIllegalArgumentException().isThrownBy(() -> TesseraValidator.bundled("0.7.0"))
			.withMessageContaining("0.3.0, 0.4.0, 0.5.0, 0.6.0");
	}

	private static ObjectNode stamped(String version) {
		ObjectNode city = Jsons.mapper().createObjectNode();
		city.putObject("metadata").putObject("tessera_format").put("name", "tessera").put("version", version);
		return city;
	}

	@Test
	void aMissingFileIsNamed() {
		assertThatIllegalStateException().isThrownBy(() -> TesseraSchema.read("0.3.0/none.json"))
			.withMessageContaining("none.json");
	}

	private static String sha256(String text) throws NoSuchAlgorithmException {
		return HexFormat.of()
			.formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
	}

}
