package com.cui.project.es;

import com.cui.project.model.dto.interfaceInfo.InterfaceInfoEsDTO;

import org.springframework.data.elasticsearch.repository.ElasticsearchRepository;

/**
 * @author: 崔老爷
 * Date: 2024/10/23 8:47
 * @Description:
 */
public interface InterfaceInfoEsRepository extends ElasticsearchRepository<InterfaceInfoEsDTO, Long> {

}
