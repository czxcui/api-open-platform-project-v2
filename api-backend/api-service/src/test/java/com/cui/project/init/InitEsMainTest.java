package com.cui.project.init;

import com.api.common.model.entity.InterfaceInfo;
import com.cui.project.es.InterfaceInfoEsRepository;
import com.cui.project.service.InterfaceInfoService;
import com.cui.project.model.dto.interfaceInfo.InterfaceInfoEsDTO;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanUtils;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.elasticsearch.core.ElasticsearchRestTemplate;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;

import javax.annotation.Resource;

import java.util.List;
import java.util.stream.Collectors;

/**
 * @author: 崔老爷
 * Date: 2024/10/23 8:51
 * @Description:
 */
@SpringBootTest
@Slf4j
class InitEsMainTest {
    @Resource
    private InterfaceInfoService interfaceInfoService;
    @Resource
    private InterfaceInfoEsRepository interfaceInfoEsRepository;
    @Resource
    private ElasticsearchRestTemplate elasticsearchRestTemplate;

    @Test
    void create_ES_InterfaceInfo_Table() {
        IndexOperations indexOperations = elasticsearchRestTemplate.indexOps(IndexCoordinates.of("interface_info_index"));
        if (!indexOperations.exists()) {
            // 定义索引的 JSON 设置和映射
            String indexMappingJson = "{\n" +
                    "    \"mappings\": {\n" +
                    "        \"properties\": {\n" +
                    "            \"id\": {\n" +
                    "                \"type\": \"long\"\n" +
                    "            },\n" +
                    "            \"name\": {\n" +
                    "                \"type\": \"text\",\n" +
                    "                \"analyzer\": \"ik_max_word\",\n" +
                    "                \"search_analyzer\": \"ik_smart\",\n" +
                    "                \"fields\": {\n" +
                    "                    \"keyword\": {\n" +
                    "                        \"type\": \"keyword\",\n" +
                    "                        \"ignore_above\": 256\n" +
                    "                    }\n" +
                    "                }\n" +
                    "            },\n" +
                    "            \"description\": {\n" +
                    "                \"type\": \"text\",\n" +
                    "                \"analyzer\": \"ik_max_word\",\n" +
                    "                \"search_analyzer\": \"ik_smart\",\n" +
                    "                \"fields\": {\n" +
                    "                    \"keyword\": {\n" +
                    "                        \"type\": \"keyword\",\n" +
                    "                        \"ignore_above\": 256\n" +
                    "                    }\n" +
                    "                }\n" +
                    "            },\n" +
                    "            \"url\": {\n" +
                    "                \"type\": \"keyword\"\n" +
                    "            },\n" +
                    "            \"requestHeader\": {\n" +
                    "                \"type\": \"text\",\n" +
                    "                \"analyzer\": \"standard\"\n" +
                    "            },\n" +
                    "            \"responseHeader\": {\n" +
                    "                \"type\": \"text\",\n" +
                    "                \"analyzer\": \"standard\"\n" +
                    "            },\n" +
                    "            \"status\": {\n" +
                    "                \"type\": \"integer\"\n" +
                    "            },\n" +
                    "            \"method\": {\n" +
                    "                \"type\": \"keyword\"\n" +
                    "            },\n" +
                    "            \"userId\": {\n" +
                    "                \"type\": \"long\"\n" +
                    "            },\n" +
                    "            \"createTime\": {\n" +
                    "                \"type\": \"date\"\n" +
                    "            },\n" +
                    "            \"updateTime\": {\n" +
                    "                \"type\": \"date\"\n" +
                    "            },\n" +
                    "            \"isDelete\": {\n" +
                    "                \"type\": \"integer\"\n" +
                    "            },\n" +
                    "            \"requestParams\": {\n" +
                    "                \"type\": \"text\",\n" +
                    "                \"analyzer\": \"standard\"\n" +
                    "            },\n" +
                    "            \"imageUrl\": {\n" +
                    "                \"type\": \"keyword\"\n" +
                    "            },\n" +
                    "            \"host\": {\n" +
                    "                \"type\": \"keyword\"\n" +
                    "            },\n" +
                    "            \"result\": {\n" +
                    "                \"type\": \"text\",\n" +
                    "                \"analyzer\": \"standard\"\n" +
                    "            },\n" +
                    "            \"resultType\": {\n" +
                    "                \"type\": \"keyword\"\n" +
                    "            }\n" +
                    "        }\n" +
                    "    }\n" +
                    "}";
            // 创建索引并应用映射
            indexOperations.create();
            indexOperations.createMapping().fromJson(indexMappingJson);
            System.out.println("索引已创建");
        } else {
            System.out.println("索引已存在");
        }

    }

    /**
     * 全量加载数据到es中
     */
    @Test
    void load_Mysql_InterfaceInfo_Table_To_ES() {
        List<InterfaceInfo> list = interfaceInfoService.list();
        List<InterfaceInfoEsDTO> infoEsDTOS = list.stream().map(item -> {
            InterfaceInfoEsDTO dto = new InterfaceInfoEsDTO();
            BeanUtils.copyProperties(item, dto);
            return dto;
        }).collect(Collectors.toList());
        interfaceInfoEsRepository.saveAll(infoEsDTOS);
    }
}