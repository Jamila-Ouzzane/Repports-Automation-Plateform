package com.automation.reporting;

import static org.assertj.core.api.Assertions.assertThat;

import com.automation.reporting.data.MockDataSource;
import com.automation.reporting.data.ProductionDataSource;
import com.automation.reporting.importer.ImportMappingProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:test")
class ReportingApplicationTests {

	@Autowired
	ImportMappingProperties mapping;

	@Autowired
	ProductionDataSource dataSource;

	@Test
	void contextLoads() {
		assertThat(dataSource).isInstanceOf(MockDataSource.class);
	}

	@Test
	void columnMappingIsReadFromConfiguration() {
		assertThat(mapping.production().sheet()).isEqualTo("Production");
		assertThat(mapping.production().column("date")).isEqualTo("Production_Date");
		assertThat(mapping.production().column("qty-produced")).isEqualTo("Qty_Produced");
		assertThat(mapping.defects().column("defect-type")).isEqualTo("Defect_Type");
	}

}
