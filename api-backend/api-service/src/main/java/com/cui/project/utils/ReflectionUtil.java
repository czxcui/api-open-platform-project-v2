package com.cui.project.utils;

import org.springframework.data.elasticsearch.annotations.Document;

import java.io.File;
import java.io.FileFilter;
import java.io.IOException;
import java.net.URL;
import java.net.URLDecoder;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * @author: 崔老爷
 * Date: 2024/10/23 10:52
 * @Description:
 */
public class ReflectionUtil {


    /**
     * 根据包名获取包下面所有的类名
     *
     * @param pack
     * @return
     */
    public static Set<Class<?>> getClasses(String pack) {
        //第一个class类的集合
        Set<Class<?>> classes = new LinkedHashSet<>();
        // 获取包的名字 并进行替换
        String packageName = pack;
        String packageDirName = packageName.replace('.', '/');
        // 定义一个枚举的集合 并进行循环来处理这个目录下的things
        Enumeration<URL> dirs;
        try {
            //使用Thread.currentThread().getContextClassLoader().getResources(packagePath)获取指定包路径下的所有资源
            dirs = Thread.currentThread().getContextClassLoader().getResources(packageDirName);
            while (dirs.hasMoreElements()) {
                // 获取下一个元素
                final URL url = dirs.nextElement();
                // 得到协议的名称
                //用于获取 URL 对象所使用的协议类型。协议表示资源的访问方式，如 http, https, file, ftp 等。
                String protocol = url.getProtocol();
                if ("file".equals(protocol)) {
                    // 获取包的物理路径
                    String filePath = URLDecoder.decode(url.getFile(), "UTF-8");
                    // 以文件的方式扫描整个包下的文件 并添加到集合中
                    findClassesInPackageByFile(packageName, filePath, true, classes);
                } else if ("jar".equals(protocol)) {

                }
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        return classes;
    }


    private static void findClassesInPackageByFile(String packageName, String packagePath, final boolean recursive, Set<Class<?>> classes) {
        // 获取此包的目录 建立一个File
        File dir = new File(packagePath);
        // 如果不存在或者 也不是目录就直接返回
        if (!dir.exists() || !dir.isDirectory()) {
            // log.warn("用户定义包名 " + packageName + " 下没有任何文件");
            return;
        }
        // 如果存在 就获取包下的所有文件 包括目录
        File[] dirfiles = dir.listFiles(new FileFilter() {
            // 自定义过滤规则 如果可以循环(包含子目录) 或则是以.class结尾的文件(编译好的java类文件)
            @Override
            public boolean accept(File file) {
                return (recursive && file.isDirectory()) || file.getName().endsWith(".class");
            }
        });
        // 循环所有文件
        for (File file : dirfiles) {
            //如果是目录，则继续扫描
            if (file.isDirectory()) {
                findClassesInPackageByFile(packageName + "." + file.getName(), file.getAbsolutePath(), recursive, classes);
            } else {
                // 如果是java类文件 去掉后面的.class 只留下类名
                String className = file.getName().substring(0, file.getName().length() - 6);
                try {
                    //这里用forName有一些不好，会触发static方法，没有使用classLoader的load干净
                    //根据包命获取对应的类
                    classes.add(Thread.currentThread().getContextClassLoader().loadClass(packageName + '.' + className));
                } catch (ClassNotFoundException e) {
                    // log.error("添加用户自定义视图类错误 找不到此类的.class文件");
                    e.printStackTrace();
                }

            }
        }
    }

    public static String getEsDtoClass(Class<?> clazz) {
        // 检查类是否标记了 @Document 注解
        if (clazz.isAnnotationPresent(Document.class)) {
            Document annotation = clazz.getAnnotation(Document.class);
            return annotation.indexName();
        }
        return null;
    }
}
